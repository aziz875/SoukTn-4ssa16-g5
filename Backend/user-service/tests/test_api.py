from collections.abc import Generator
from uuid import UUID

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.engine import Engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.auth import Principal, get_current_principal
from app.config import Settings
from app.database import Base, ensure_schema_columns, get_db
from app.keycloak import verify_password
from app.main import create_app, get_keycloak_client
from app.models import UserProfile


@pytest.fixture
def engine() -> Generator[Engine, None, None]:
    test_engine = create_engine(
        "sqlite+pysqlite:///:memory:",
        connect_args={"check_same_thread": False},
        poolclass=StaticPool,
    )
    yield test_engine
    test_engine.dispose()


@pytest.fixture
def client(engine: Engine) -> Generator[TestClient, None, None]:
    session_factory = sessionmaker(bind=engine, autoflush=False, expire_on_commit=False)
    test_app = create_app(
        settings=Settings(eureka_enabled=False),
        database_url="sqlite+pysqlite:///:memory:",
    )
    test_app.dependency_overrides[get_current_principal] = lambda: Principal("keycloak-subject-1", frozenset())

    def get_test_db() -> Generator:
        with session_factory() as session:
            yield session

    test_app.dependency_overrides[get_db] = get_test_db
    Base.metadata.create_all(bind=engine)
    with TestClient(test_app) as test_client:
        yield test_client


def test_profile_crud_remains_protected_after_public_creation(client: TestClient) -> None:
    client.app.dependency_overrides[get_current_principal] = lambda: Principal("admin-user", frozenset({"ADMIN"}))
    create_response = client.post(
        "/api/users",
        json={
            "first_name": "Ahmed",
            "last_name": "Test",
            "email": "ahmed@example.com",
            "phone": "+21612345678",
        },
    )
    assert create_response.status_code == 201
    profile_id = create_response.json()["id"]
    assert str(UUID(profile_id)) == profile_id

    client.app.dependency_overrides[get_current_principal] = lambda: Principal(profile_id, frozenset())
    profile_url = f"/api/users/{profile_id}"
    assert client.get(profile_url).json()["email"] == "ahmed@example.com"

    update_response = client.put(
        profile_url,
        json={
            "first_name": "Ahmed",
            "last_name": "Updated",
            "email": "ahmed@example.com",
            "phone": "+21698765432",
        },
    )
    assert update_response.status_code == 200
    assert update_response.json()["last_name"] == "Updated"

    assert client.delete(profile_url).status_code == 204
    assert client.get(profile_url).status_code == 404


def test_profile_operations_require_authentication() -> None:
    test_app = create_app(
        settings=Settings(eureka_enabled=False),
        database_url="sqlite+pysqlite:///:memory:",
    )
    with TestClient(test_app) as test_client:
        response = test_client.get("/api/users")
    assert response.status_code == 401


def test_direct_profile_creation_requires_admin(engine: Engine) -> None:
    test_app = create_app(
        settings=Settings(eureka_enabled=False),
        database_url="sqlite+pysqlite:///:memory:",
    )

    def get_test_db() -> Generator:
        with sessionmaker(bind=engine, autoflush=False, expire_on_commit=False)() as session:
            yield session

    test_app.dependency_overrides[get_db] = get_test_db
    Base.metadata.create_all(bind=engine)
    with TestClient(test_app) as test_client:
        payload = {
            "first_name": "Public",
            "last_name": "Registration",
            "email": "public@example.com",
        }
        unauthenticated = test_client.post("/api/users", json=payload)
        assert unauthenticated.status_code == 401

        test_app.dependency_overrides[get_current_principal] = lambda: Principal("client-user", frozenset())
        forbidden = test_client.post("/api/users", json=payload)
        assert forbidden.status_code == 403

        test_app.dependency_overrides[get_current_principal] = lambda: Principal("admin-user", frozenset({"ADMIN"}))
        response = test_client.post(
            "/api/users",
            json=payload,
        )
    assert response.status_code == 201
    assert str(UUID(response.json()["id"])) == response.json()["id"]


def test_non_admin_cannot_list_profiles(client: TestClient) -> None:
    response = client.get("/api/users")
    assert response.status_code == 403


def test_admin_can_list_profiles_and_other_users_cannot_read_them(client: TestClient) -> None:
    client.app.dependency_overrides[get_current_principal] = lambda: Principal("admin-user", frozenset({"ADMIN"}))
    created = client.post(
        "/api/users",
        json={"first_name": "Ahmed", "last_name": "Test", "email": "ahmed@example.com"},
    )
    assert created.status_code == 201
    profile_id = created.json()["id"]
    client.app.dependency_overrides[get_current_principal] = lambda: Principal("another-user", frozenset())
    assert client.get(f"/api/users/{profile_id}").status_code == 403

    client.app.dependency_overrides[get_current_principal] = lambda: Principal("admin-user", frozenset({"ADMIN"}))
    response = client.get("/api/users")
    assert response.status_code == 200
    assert len(response.json()) == 1


def test_swagger_includes_bearer_authentication(client: TestClient) -> None:
    openapi = client.get("/openapi.json").json()
    assert openapi["components"]["securitySchemes"]["HTTPBearer"]["scheme"] == "bearer"
    assert "/api/users" in openapi["paths"]
    assert openapi["paths"]["/api/users"]["post"]["security"]
    assert openapi["paths"]["/api/users"]["get"]["security"]


def test_duplicate_email_is_rejected(client: TestClient) -> None:
    client.app.dependency_overrides[get_current_principal] = lambda: Principal("admin-user", frozenset({"ADMIN"}))
    profile = {
        "first_name": "Ahmed",
        "last_name": "Test",
        "email": "ahmed@example.com",
    }
    assert client.post("/api/users", json=profile).status_code == 201
    assert client.post("/api/users", json=profile).status_code == 409


class FakeKeycloakClient:
    def __init__(self) -> None:
        self.created_users: list[dict[str, str]] = []
        self.deleted_users: list[str] = []

    async def create_user(
        self,
        *,
        username: str,
        email: str,
        first_name: str,
        last_name: str,
        password: str,
    ) -> str:
        user_id = "11111111-1111-1111-1111-111111111111"
        self.created_users.append(
            {
                "id": user_id,
                "username": username,
                "email": email,
                "first_name": first_name,
                "last_name": last_name,
                "password": password,
            }
        )
        return user_id

    async def login(self, username: str, password: str) -> dict[str, object]:
        from fastapi import HTTPException, status

        if username in ("yasmine@example.com", "yasmine") and password == "Secret123!":
            return {
                "access_token": "kc-jwt-token-xyz",
                "refresh_token": "kc-refresh-xyz",
                "token_type": "Bearer",
                "expires_in": 300,
                "scope": "openid profile email",
            }
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid credentials")

    async def delete_user(self, user_id: str) -> None:
        self.deleted_users.append(user_id)


def test_signup_login_and_signin_hash_password_and_return_token(engine: Engine) -> None:
    session_factory = sessionmaker(bind=engine, autoflush=False, expire_on_commit=False)
    fake_kc = FakeKeycloakClient()
    test_app = create_app(
        settings=Settings(eureka_enabled=False),
        database_url="sqlite+pysqlite:///:memory:",
    )

    def get_test_db() -> Generator:
        with session_factory() as session:
            yield session

    test_app.dependency_overrides[get_db] = get_test_db
    test_app.dependency_overrides[get_keycloak_client] = lambda: fake_kc
    Base.metadata.create_all(bind=engine)
    ensure_schema_columns(engine)

    with TestClient(test_app) as test_client:
        signup_resp = test_client.post(
            "/api/users/signup",
            json={
                "first_name": "Yasmine",
                "last_name": "Ben",
                "email": "yasmine@example.com",
                "phone": "+21655000111",
                "password": "Secret123!",
            },
        )
        assert signup_resp.status_code == 201
        body = signup_resp.json()
        assert body["access_token"] == "kc-jwt-token-xyz"
        assert body["token_type"] == "Bearer"
        assert body["user"]["id"] == "11111111-1111-1111-1111-111111111111"
        assert "password" not in body["user"]

        with session_factory() as session:
            saved = session.get(UserProfile, "11111111-1111-1111-1111-111111111111")
            assert saved is not None
            assert saved.password is not None
            assert saved.password != "Secret123!"
            assert verify_password("Secret123!", saved.password)

        login_resp = test_client.post(
            "/api/users/login",
            json={"email": "yasmine@example.com", "password": "Secret123!"},
        )
        assert login_resp.status_code == 200
        assert login_resp.json()["access_token"] == "kc-jwt-token-xyz"

        signin_resp = test_client.post(
            "/api/users/signin",
            json={"username": "yasmine@example.com", "password": "Secret123!"},
        )
        assert signin_resp.status_code == 200
        assert signin_resp.json()["access_token"] == "kc-jwt-token-xyz"

        bad_login = test_client.post(
            "/api/users/login",
            json={"email": "yasmine@example.com", "password": "wrong"},
        )
        assert bad_login.status_code == 401
