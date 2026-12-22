from collections.abc import Iterator
from functools import lru_cache

from sqlalchemy import Engine, create_engine
from sqlalchemy.engine import URL, make_url
from sqlalchemy.exc import ArgumentError
from sqlalchemy.orm import Session

from app.core.config import get_settings


def postgres_url(connection_string: str) -> URL:
    try:
        url = make_url(connection_string)
    except ArgumentError:
        raise ValueError("Invalid PostgreSQL connection URL.") from None
    if url.get_backend_name() != "postgresql":
        raise ValueError("A PostgreSQL connection URL is required.")
    return url.set(drivername="postgresql+psycopg")


@lru_cache
def get_engine() -> Engine:
    settings = get_settings()
    return create_engine(
        postgres_url(settings.database_url.get_secret_value()),
        pool_pre_ping=True,
    )


def get_session() -> Iterator[Session]:
    with Session(get_engine()) as session:
        yield session
