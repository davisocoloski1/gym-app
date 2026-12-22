from functools import lru_cache
from pathlib import Path

from pydantic import PositiveInt, SecretStr, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

BACKEND_DIR = Path(__file__).resolve().parents[2]


class Settings(BaseSettings):
    database_url: SecretStr
    database_url_unpooled: SecretStr

    model_config = SettingsConfigDict(
        env_file=BACKEND_DIR / ".env",
        env_file_encoding="utf-8",
        extra="ignore",
        hide_input_in_errors=True,
    )


@lru_cache
def get_settings() -> Settings:
    return Settings()


class AuthSettings(BaseSettings):
    auth_jwt_secret: SecretStr
    model_config = Settings.model_config

    @field_validator("auth_jwt_secret")
    @classmethod
    def validate_secret(cls, value: SecretStr) -> SecretStr:
        if len(value.get_secret_value().encode()) < 32:
            raise ValueError("AUTH_JWT_SECRET must have at least 32 bytes.")
        return value


@lru_cache
def get_auth_settings() -> AuthSettings:
    return AuthSettings()


class OpenAISettings(BaseSettings):
    openai_api_key: SecretStr | None = None
    openai_vision_model: str = "gpt-6-luna"
    openai_global_daily_limit: PositiveInt = 200
    model_config = Settings.model_config


@lru_cache
def get_openai_settings() -> OpenAISettings:
    return OpenAISettings()
