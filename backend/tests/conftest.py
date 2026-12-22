from collections.abc import Iterator
from pathlib import Path
from secrets import token_hex

import pytest
from dotenv import dotenv_values
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import Session
from sqlalchemy.pool import NullPool

from app.core.config import get_auth_settings
from app.db.session import get_session, postgres_url
from app.main import app
from app.validation import provider

TEST_ENV_FILE = Path(__file__).resolve().parents[1] / ".env.test"


@pytest.fixture(autouse=True)
def prevent_unintended_api_calls(
    request: pytest.FixtureRequest, monkeypatch: pytest.MonkeyPatch
) -> None:
    if request.node.get_closest_marker("live_openai") is None:

        def disabled():
            raise provider.ProviderUnavailable()

        monkeypatch.setattr(provider, "get_client", disabled)


@pytest.fixture
def auth_client(
    monkeypatch: pytest.MonkeyPatch,
) -> Iterator[tuple[TestClient, Session]]:
    if not TEST_ENV_FILE.is_file():
        pytest.skip("The isolated test database is not configured.")
    settings = dotenv_values(TEST_ENV_FILE)
    assert settings.get("NEON_BRANCH") == "testing"
    direct_url = settings.get("DATABASE_URL_UNPOOLED")
    if not direct_url:
        pytest.fail("The isolated test URL is missing.")

    monkeypatch.setenv("AUTH_JWT_SECRET", token_hex(48))
    get_auth_settings.cache_clear()
    engine = create_engine(postgres_url(direct_url), poolclass=NullPool)
    with engine.connect() as connection:
        transaction = connection.begin()

        def test_session() -> Iterator[Session]:
            with Session(
                bind=connection, join_transaction_mode="create_savepoint"
            ) as db:
                yield db

        app.dependency_overrides[get_session] = test_session
        try:
            with TestClient(app) as client:
                with Session(
                    bind=connection, join_transaction_mode="create_savepoint"
                ) as db:
                    yield client, db
        finally:
            app.dependency_overrides.pop(get_session, None)
            transaction.rollback()
            get_auth_settings.cache_clear()
            engine.dispose()
