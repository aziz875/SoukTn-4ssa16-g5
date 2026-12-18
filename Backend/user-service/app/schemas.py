from datetime import datetime

from pydantic import BaseModel, ConfigDict, EmailStr, Field, model_validator


class UserProfileInput(BaseModel):
    first_name: str = Field(min_length=1, max_length=100)
    last_name: str = Field(min_length=1, max_length=100)
    email: EmailStr
    phone: str | None = Field(default=None, max_length=30)
    password: str | None = Field(default=None, min_length=6, max_length=128)


class UserProfileResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    first_name: str
    last_name: str
    email: EmailStr
    phone: str | None = None
    created_at: datetime
    updated_at: datetime


class UserSignupInput(BaseModel):
    first_name: str = Field(min_length=1, max_length=100)
    last_name: str = Field(min_length=1, max_length=100)
    email: EmailStr
    phone: str | None = Field(default=None, max_length=30)
    username: str | None = Field(default=None, min_length=1, max_length=100)
    password: str = Field(min_length=6, max_length=128)


class LoginInput(BaseModel):
    username: str | None = Field(default=None, min_length=1, max_length=254)
    email: EmailStr | None = None
    password: str = Field(min_length=1, max_length=128)

    @model_validator(mode="after")
    def require_identifier(self) -> "LoginInput":
        if not self.username and not self.email:
            raise ValueError("Either 'username' or 'email' must be provided")
        return self

    @property
    def identifier(self) -> str:
        return (self.username or str(self.email)).strip()


class TokenResponse(BaseModel):
    access_token: str
    refresh_token: str | None = None
    token_type: str = "Bearer"
    expires_in: int | None = None
    refresh_expires_in: int | None = None
    scope: str | None = None


class SignupResponse(BaseModel):
    user: UserProfileResponse
    access_token: str | None = None
    refresh_token: str | None = None
    token_type: str = "Bearer"
    expires_in: int | None = None
    scope: str | None = None
