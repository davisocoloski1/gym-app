from datetime import datetime
from typing import Annotated, Literal
from unicodedata import category

from pydantic import BaseModel, EmailStr, Field, SecretStr, field_validator


class Credentials(BaseModel):
    email: EmailStr
    password: SecretStr

    @field_validator("email")
    @classmethod
    def normalize_email(cls, value: str) -> str:
        normalized = value.casefold()
        if len(normalized) > 254:
            raise ValueError("Email is too long.")
        return normalized

    @field_validator("password")
    @classmethod
    def password_length(cls, value: SecretStr) -> SecretStr:
        if not 1 <= len(value.get_secret_value()) <= 256:
            raise ValueError("Password must contain between 1 and 256 characters.")
        return value


class RegisterRequest(Credentials):
    name: Annotated[str, Field(min_length=1, max_length=120)]

    @field_validator("name", mode="before")
    @classmethod
    def trim_name(cls, value: object) -> object:
        return value.strip() if isinstance(value, str) else value

    @field_validator("password")
    @classmethod
    def password_policy(cls, value: SecretStr) -> SecretStr:
        password = value.get_secret_value()
        if (
            len(password) < 12
            or not any(character.isdigit() for character in password)
            or not any(category(character)[0] in {"P", "S"} for character in password)
        ):
            raise ValueError(
                "Password requires at least 12 characters, one number and one symbol."
            )
        return value


class RefreshRequest(BaseModel):
    refresh_token: Annotated[SecretStr, Field(min_length=1, max_length=256)]
    recovery_key: Annotated[SecretStr, Field(min_length=64, max_length=128)] | None = (
        None
    )


class TokenResponse(BaseModel):
    token_type: Literal["bearer"] = "bearer"
    access_token: str
    refresh_token: str
    expires_in: int
    session_expires_at: datetime
