import asyncio
import logging
from contextlib import asynccontextmanager, suppress
from datetime import datetime, timezone
from typing import Annotated
from uuid import uuid4

from fastapi import Depends, FastAPI, HTTPException, Query, Request, Response, status
from sqlalchemy import select, text
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.auth import CurrentPrincipal, Principal
from app.database import (
    Base,
    create_database_engine,
    create_session_factory,
    ensure_database_exists,
    ensure_schema_columns,
    get_db,
)
from app.keycloak import KeycloakAuthClient, hash_password
from app.models import UserProfile
from app.messaging import UserRegisteredPublisher
from app.registry import EurekaRegistration
from app.schemas import (
    LoginInput,
    SignupResponse,
    TokenResponse,
    UserProfileInput,
    UserProfileResponse,
    UserSignupInput,
)

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)


def _require_admin(principal: Principal) -> None:
    if not principal.is_admin:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Admin role required")


def _require_owner_or_admin(principal: Principal, user_id: str) -> None:
    if principal.subject != user_id and not principal.is_admin:
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN, detail="Profile access denied")


def get_keycloak_client(request: Request) -> KeycloakAuthClient:
    return request.app.state.keycloak


def create_app(settings: Settings | None = None, database_url: str | None = None) -> FastAPI:
    service_settings = settings or get_settings()
    engine = create_database_engine(database_url or service_settings.database_url)
    session_factory = create_session_factory(engine)
    eureka = EurekaRegistration(service_settings)
    keycloak = KeycloakAuthClient(service_settings)
    user_registered_publisher = UserRegisteredPublisher(service_settings)

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        ensure_database_exists(engine)
        Base.metadata.create_all(bind=engine)
        ensure_schema_columns(engine)
        await eureka.register()
        heartbeat_task = asyncio.create_task(eureka.run_heartbeats())
        try:
            yield
        finally:
            await user_registered_publisher.close()
            heartbeat_task.cancel()
            with suppress(asyncio.CancelledError):
                await heartbeat_task
            await eureka.deregister()
            engine.dispose()

    app = FastAPI(
        title="SoukTn User Service API",
        description="Public signup/login with Keycloak tokens and protected profile management.",
        version="1.0.0",
        lifespan=lifespan,
    )
    app.state.session_factory = session_factory
    app.state.settings = service_settings
    app.state.keycloak = keycloak
    app.state.user_registered_publisher = user_registered_publisher

    @app.get("/actuator/health", tags=["Health"])
    def health(db: Annotated[Session, Depends(get_db)]) -> dict[str, object]:
        db.execute(text("SELECT 1"))
        return {"status": "UP", "components": {"db": {"status": "UP"}}}

    @app.post(
        "/api/users/signup",
        response_model=SignupResponse,
        status_code=status.HTTP_201_CREATED,
        tags=["Authentication"],
    )
    async def signup(
        payload: UserSignupInput,
        db: Annotated[Session, Depends(get_db)],
        kc: Annotated[KeycloakAuthClient, Depends(get_keycloak_client)],
    ) -> SignupResponse:
        if db.scalar(select(UserProfile).where(UserProfile.email == payload.email)) is not None:
            raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Email is already in use")

        login_name = payload.username or str(payload.email)
        keycloak_id = await kc.create_user(
            username=login_name,
            email=str(payload.email),
            first_name=payload.first_name,
            last_name=payload.last_name,
            password=payload.password,
        )

        now = datetime.now(timezone.utc).replace(tzinfo=None)
        profile = UserProfile(
            id=keycloak_id,
            first_name=payload.first_name,
            last_name=payload.last_name,
            email=str(payload.email),
            phone=payload.phone,
            password=hash_password(payload.password),
            created_at=now,
            updated_at=now,
        )
        db.add(profile)
        try:
            db.commit()
        except IntegrityError as exception:
            db.rollback()
            await kc.delete_user(keycloak_id)
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="A profile or email already exists",
            ) from exception
        db.refresh(profile)
        await user_registered_publisher.publish(profile)

        token_data: dict[str, object] = {}
        try:
            token_data = await kc.login(login_name, payload.password)
        except HTTPException:
            # Profile and Keycloak account were created; caller can still log in explicitly.
            token_data = {}

        return SignupResponse(
            user=UserProfileResponse.model_validate(profile),
            access_token=token_data.get("access_token") if isinstance(token_data.get("access_token"), str) else None,
            refresh_token=token_data.get("refresh_token") if isinstance(token_data.get("refresh_token"), str) else None,
            token_type=str(token_data.get("token_type") or "Bearer"),
            expires_in=token_data.get("expires_in") if isinstance(token_data.get("expires_in"), int) else None,
            scope=token_data.get("scope") if isinstance(token_data.get("scope"), str) else None,
        )

    @app.post("/api/users/login", response_model=TokenResponse, tags=["Authentication"])
    @app.post("/api/users/signin", response_model=TokenResponse, tags=["Authentication"])
    async def login(
        payload: LoginInput,
        kc: Annotated[KeycloakAuthClient, Depends(get_keycloak_client)],
    ) -> TokenResponse:
        token_data = await kc.login(payload.identifier, payload.password)
        return TokenResponse(
            access_token=str(token_data["access_token"]),
            refresh_token=token_data.get("refresh_token") if isinstance(token_data.get("refresh_token"), str) else None,
            token_type=str(token_data.get("token_type") or "Bearer"),
            expires_in=token_data.get("expires_in") if isinstance(token_data.get("expires_in"), int) else None,
            refresh_expires_in=(
                token_data.get("refresh_expires_in")
                if isinstance(token_data.get("refresh_expires_in"), int)
                else None
            ),
            scope=token_data.get("scope") if isinstance(token_data.get("scope"), str) else None,
        )

    @app.post(
        "/api/users",
        response_model=UserProfileResponse,
        status_code=status.HTTP_201_CREATED,
        tags=["User Profiles"],
    )
    async def create_user(
        payload: UserProfileInput,
        db: Annotated[Session, Depends(get_db)],
        principal: CurrentPrincipal,
    ) -> UserProfile:
        _require_admin(principal)
        if db.scalar(select(UserProfile).where(UserProfile.email == payload.email)) is not None:
            raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Email is already in use")

        now = datetime.now(timezone.utc).replace(tzinfo=None)
        data = payload.model_dump()
        raw_password = data.pop("password", None)
        profile = UserProfile(
            id=str(uuid4()),
            password=hash_password(raw_password) if raw_password else None,
            created_at=now,
            updated_at=now,
            **data,
        )
        db.add(profile)
        try:
            db.commit()
        except IntegrityError as exception:
            db.rollback()
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="A profile or email already exists",
            ) from exception
        db.refresh(profile)
        await user_registered_publisher.publish(profile)
        return profile

    @app.get("/api/users", response_model=list[UserProfileResponse], tags=["User Profiles"])
    def list_users(
        db: Annotated[Session, Depends(get_db)],
        principal: CurrentPrincipal,
        offset: Annotated[int, Query(ge=0)] = 0,
        limit: Annotated[int, Query(ge=1, le=100)] = 50,
    ) -> list[UserProfile]:
        _require_admin(principal)
        return list(db.scalars(select(UserProfile).offset(offset).limit(limit)).all())

    @app.get("/api/users/{user_id}", response_model=UserProfileResponse, tags=["User Profiles"])
    def get_user(
        user_id: str,
        db: Annotated[Session, Depends(get_db)],
        principal: CurrentPrincipal,
    ) -> UserProfile:
        _require_owner_or_admin(principal, user_id)
        profile = db.get(UserProfile, user_id)
        if profile is None:
            raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User profile not found")
        return profile

    @app.put("/api/users/{user_id}", response_model=UserProfileResponse, tags=["User Profiles"])
    def update_user(
        user_id: str,
        payload: UserProfileInput,
        db: Annotated[Session, Depends(get_db)],
        principal: CurrentPrincipal,
    ) -> UserProfile:
        _require_owner_or_admin(principal, user_id)
        profile = db.get(UserProfile, user_id)
        if profile is None:
            raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User profile not found")
        duplicate = db.scalar(select(UserProfile).where(UserProfile.email == payload.email, UserProfile.id != user_id))
        if duplicate is not None:
            raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Email is already in use")
        for field, value in payload.model_dump().items():
            if field == "password":
                if value is not None:
                    setattr(profile, "password", hash_password(value))
            else:
                setattr(profile, field, value)
        try:
            db.commit()
        except IntegrityError as exception:
            db.rollback()
            raise HTTPException(status_code=status.HTTP_409_CONFLICT, detail="Email is already in use") from exception
        db.refresh(profile)
        return profile

    @app.delete("/api/users/{user_id}", status_code=status.HTTP_204_NO_CONTENT, tags=["User Profiles"])
    def delete_user(
        user_id: str,
        db: Annotated[Session, Depends(get_db)],
        principal: CurrentPrincipal,
    ) -> Response:
        _require_owner_or_admin(principal, user_id)
        profile = db.get(UserProfile, user_id)
        if profile is None:
            raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="User profile not found")
        db.delete(profile)
        db.commit()
        return Response(status_code=status.HTTP_204_NO_CONTENT)

    return app


app = create_app()
