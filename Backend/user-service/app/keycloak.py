import hashlib
import hmac
import logging
import os
from urllib.parse import urlparse

import httpx
from fastapi import HTTPException, status

from app.config import Settings

logger = logging.getLogger(__name__)

_PBKDF2_ITERATIONS = 100_000


def hash_password(password: str) -> str:
    """Hash a raw password with PBKDF2-SHA256 and a random salt."""
    salt = os.urandom(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, _PBKDF2_ITERATIONS)
    return f"pbkdf2_sha256${_PBKDF2_ITERATIONS}${salt.hex()}${digest.hex()}"


def verify_password(password: str, encoded: str) -> bool:
    """Verify a raw password against a stored PBKDF2-SHA256 hash."""
    try:
        algorithm, iterations_str, salt_hex, digest_hex = encoded.split("$", 3)
        if algorithm != "pbkdf2_sha256":
            return False
        candidate = hashlib.pbkdf2_hmac(
            "sha256",
            password.encode("utf-8"),
            bytes.fromhex(salt_hex),
            int(iterations_str),
        )
        return hmac.compare_digest(candidate.hex(), digest_hex)
    except ValueError:
        return False


def _parse_keycloak_issuer(issuer_url: str) -> tuple[str, str]:
    clean = issuer_url.rstrip("/")
    marker = "/realms/"
    if marker not in clean:
        parsed = urlparse(clean)
        base = f"{parsed.scheme}://{parsed.netloc}" if parsed.scheme and parsed.netloc else clean
        return base, "marketplace"
    base, realm = clean.split(marker, 1)
    return base, realm.split("/", 1)[0]


class KeycloakAuthClient:
    """Client for Keycloak OpenID Connect token exchange and Admin user provisioning."""

    def __init__(self, settings: Settings):
        self.settings = settings
        self.issuer_url = settings.keycloak_issuer_url.rstrip("/")
        self.base_url, self.realm = _parse_keycloak_issuer(self.issuer_url)

    async def login(self, username: str, password: str) -> dict[str, object]:
        """Authenticate against Keycloak token endpoint and return token payload."""
        form: dict[str, str] = {
            "grant_type": "password",
            "client_id": self.settings.keycloak_client_id,
            "username": username,
            "password": password,
        }
        secret = self.settings.keycloak_client_secret.get_secret_value()
        if secret:
            form["client_secret"] = secret

        try:
            async with httpx.AsyncClient(timeout=self.settings.keycloak_request_timeout) as client:
                response = await client.post(
                    f"{self.issuer_url}/protocol/openid-connect/token",
                    data=form,
                )
        except httpx.HTTPError as exc:
            logger.exception("Keycloak login request failed")
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail="Keycloak authentication service is unavailable",
            ) from exc

        if response.status_code in (httpx.codes.BAD_REQUEST, httpx.codes.UNAUTHORIZED):
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Invalid credentials",
                headers={"WWW-Authenticate": "Bearer"},
            )
        if response.is_error:
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail=f"Keycloak returned status {response.status_code}",
            )
        return response.json()

    async def create_user(
        self,
        *,
        username: str,
        email: str,
        first_name: str,
        last_name: str,
        password: str,
    ) -> str:
        """Create an enabled user in Keycloak and return its UUID."""
        admin_token = await self._get_admin_token()
        headers = {"Authorization": f"Bearer {admin_token}"}
        payload = {
            "username": username,
            "email": email,
            "firstName": first_name,
            "lastName": last_name,
            "enabled": True,
            "emailVerified": True,
            "credentials": [{"type": "password", "value": password, "temporary": False}],
        }

        try:
            async with httpx.AsyncClient(timeout=self.settings.keycloak_request_timeout) as client:
                response = await client.post(
                    f"{self.base_url}/admin/realms/{self.realm}/users",
                    json=payload,
                    headers=headers,
                )
                if response.status_code == httpx.codes.CONFLICT:
                    raise HTTPException(
                        status_code=status.HTTP_409_CONFLICT,
                        detail="Email or username already exists in Keycloak",
                    )
                if response.is_error:
                    raise HTTPException(
                        status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                        detail=f"Keycloak user creation failed with status {response.status_code}",
                    )

                location = response.headers.get("Location", "")
                user_id = location.rstrip("/").rsplit("/", 1)[-1] if location else ""
                if not user_id:
                    lookup = await client.get(
                        f"{self.base_url}/admin/realms/{self.realm}/users",
                        params={"email": email, "exact": "true"},
                        headers=headers,
                    )
                    if lookup.is_success and lookup.json():
                        user_id = lookup.json()[0]["id"]
                if not user_id:
                    raise HTTPException(
                        status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                        detail="Keycloak did not return a user ID",
                    )

                if not await self._assign_default_role(client, headers, user_id, role_name="CLIENT"):
                    await self._assign_default_role(client, headers, user_id, role_name="user")
                return user_id
        except httpx.HTTPError as exc:
            logger.exception("Keycloak Admin API call failed")
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail="Keycloak Admin API is unavailable",
            ) from exc

    async def delete_user(self, user_id: str) -> None:
        """Compensate a failed signup by deleting the user from Keycloak."""
        try:
            admin_token = await self._get_admin_token()
            async with httpx.AsyncClient(timeout=self.settings.keycloak_request_timeout) as client:
                await client.delete(
                    f"{self.base_url}/admin/realms/{self.realm}/users/{user_id}",
                    headers={"Authorization": f"Bearer {admin_token}"},
                )
        except Exception:
            logger.exception("Failed to compensate Keycloak user %s", user_id)

    async def _get_admin_token(self) -> str:
        form = {
            "grant_type": "password",
            "client_id": self.settings.keycloak_admin_client_id,
            "username": self.settings.keycloak_admin_username,
            "password": self.settings.keycloak_admin_password.get_secret_value(),
        }
        try:
            async with httpx.AsyncClient(timeout=self.settings.keycloak_request_timeout) as client:
                response = await client.post(
                    f"{self.base_url}/realms/{self.settings.keycloak_admin_realm}/protocol/openid-connect/token",
                    data=form,
                )
        except httpx.HTTPError as exc:
            logger.exception("Keycloak admin token request failed")
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail="Keycloak Admin API is unavailable",
            ) from exc

        if response.is_error:
            raise HTTPException(
                status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
                detail=f"Keycloak admin authentication failed with status {response.status_code}",
            )
        return response.json()["access_token"]

    async def _assign_default_role(
        self,
        client: httpx.AsyncClient,
        headers: dict[str, str],
        user_id: str,
        role_name: str,
    ) -> bool:
        role_response = await client.get(
            f"{self.base_url}/admin/realms/{self.realm}/roles/{role_name}",
            headers=headers,
        )
        if not role_response.is_success:
            return False
        assign_response = await client.post(
            f"{self.base_url}/admin/realms/{self.realm}/users/{user_id}/role-mappings/realm",
            json=[role_response.json()],
            headers=headers,
        )
        return assign_response.is_success
