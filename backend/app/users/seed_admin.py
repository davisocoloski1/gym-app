from fastapi import HTTPException
from pydantic import SecretStr, ValidationError
from pydantic_settings import BaseSettings
from sqlalchemy import select
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.orm import Session

from app.auth.schemas import RegisterRequest
from app.auth.service import register_user
from app.core.config import Settings
from app.db.session import get_engine
from app.users.models import User, UserRole


class AdminSeedSettings(BaseSettings):
    admin_name: str
    admin_email: str
    admin_password: SecretStr
    model_config = Settings.model_config


def seed_admin(db: Session, credentials: RegisterRequest) -> bool:
    existing = db.scalar(select(User).where(User.email == credentials.email))
    if existing:
        if existing.role == UserRole.ADMIN:
            return False
        raise ValueError("The email already belongs to a regular user.")

    register_user(db, credentials, role=UserRole.ADMIN)
    return True


def main() -> None:
    try:
        settings = AdminSeedSettings()
        credentials = RegisterRequest(
            name=settings.admin_name,
            email=settings.admin_email,
            password=settings.admin_password,
        )
        with Session(get_engine()) as db:
            created = seed_admin(db, credentials)
    except ValidationError:
        raise SystemExit("Configure valid administrator seed credentials.") from None
    except (ValueError, HTTPException, SQLAlchemyError):
        raise SystemExit("Administrator seed could not be completed.") from None

    print("Administrator created." if created else "Administrator already exists.")


if __name__ == "__main__":
    main()
