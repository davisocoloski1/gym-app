from unittest.mock import MagicMock

from fastapi.testclient import TestClient
from pytest import MonkeyPatch
from sqlalchemy.exc import SQLAlchemyError

from app import main

client = TestClient(main.app)


def test_health() -> None:
    response = client.get("/api/v1/health")

    assert response.status_code == 200
    assert response.json() == {"status": "ok"}


def test_database_health(monkeypatch: MonkeyPatch) -> None:
    engine = MagicMock()
    monkeypatch.setattr(main, "get_engine", lambda: engine)

    response = client.get("/api/v1/health/db")

    assert response.status_code == 200
    assert response.json() == {"status": "ok", "database": "connected"}
    connection = engine.connect.return_value.__enter__.return_value
    assert str(connection.execute.call_args.args[0]) == "SELECT 1"


def test_database_health_when_database_is_unavailable(
    monkeypatch: MonkeyPatch,
) -> None:
    engine = MagicMock()
    engine.connect.side_effect = SQLAlchemyError("internal connection details")
    monkeypatch.setattr(main, "get_engine", lambda: engine)

    response = client.get("/api/v1/health/db")

    assert response.status_code == 503
    assert response.json() == {"detail": "Database unavailable."}
