from pathlib import Path

import pytest
from dotenv import dotenv_values
from fastapi.testclient import TestClient
from sqlalchemy import create_engine, func, select, text
from sqlalchemy.pool import NullPool

from app import main
from app.db.session import postgres_url
from app.validation.service import GLOBAL_QUOTA_LOCK

TEST_ENV_FILE = Path(__file__).resolve().parents[1] / ".env.test"


@pytest.mark.integration
def test_postgresql_connection(monkeypatch: pytest.MonkeyPatch) -> None:
    if not TEST_ENV_FILE.is_file():
        pytest.skip("The isolated test database is not configured.")

    settings = dotenv_values(TEST_ENV_FILE)
    assert settings.get("NEON_BRANCH") == "testing"
    pooled_url = settings.get("DATABASE_URL")
    direct_url = settings.get("DATABASE_URL_UNPOOLED")
    if not pooled_url or not direct_url:
        pytest.fail("The test database requires both connection URLs.")

    engine = create_engine(postgres_url(pooled_url), poolclass=NullPool)
    direct_engine = create_engine(postgres_url(direct_url), poolclass=NullPool)
    try:
        monkeypatch.setattr(main, "get_engine", lambda: engine)
        with TestClient(main.app) as client:
            response = client.get("/api/v1/health/db")
        assert response.status_code == 200
        assert response.json() == {"status": "ok", "database": "connected"}

        with direct_engine.connect() as connection:
            assert connection.scalar(text("SELECT 1")) == 1
    finally:
        engine.dispose()
        direct_engine.dispose()


@pytest.mark.integration
def test_global_quota_lock_across_connections() -> None:
    if not TEST_ENV_FILE.is_file():
        pytest.skip("The isolated test database is not configured.")
    settings = dotenv_values(TEST_ENV_FILE)
    assert settings.get("NEON_BRANCH") == "testing"
    direct_url = settings.get("DATABASE_URL_UNPOOLED")
    assert direct_url
    engine = create_engine(postgres_url(direct_url), poolclass=NullPool)
    try:
        with engine.connect() as first, engine.connect() as second:
            first.execute(select(func.pg_advisory_xact_lock(GLOBAL_QUOTA_LOCK)))
            attempt = select(func.pg_try_advisory_xact_lock(GLOBAL_QUOTA_LOCK))
            assert second.scalar(attempt) is False
            first.commit()
            assert second.scalar(attempt) is True
            second.rollback()
    finally:
        engine.dispose()
