from starlette.requests import Request

from app.auth.rate_limit import client_address


def test_render_rate_limit_uses_edge_address(monkeypatch):
    monkeypatch.setenv("RENDER", "true")
    request = Request(
        {
            "type": "http",
            "client": ("10.0.0.1", 1234),
            "headers": [
                (b"x-forwarded-for", b"192.0.2.10, 198.51.100.20"),
                (b"cf-connecting-ip", b"198.51.100.20"),
            ],
        }
    )
    assert client_address(request) == "198.51.100.20"


def test_render_rate_limit_rejects_invalid_edge_address(monkeypatch):
    monkeypatch.setenv("RENDER", "true")
    request = Request(
        {
            "type": "http",
            "client": ("192.0.2.10", 1234),
            "headers": [(b"cf-connecting-ip", b"192.0.2.10, 198.51.100.20")],
        }
    )
    assert client_address(request) == "render-unknown"
    request = Request({"type": "http", "headers": []})
    assert client_address(request) == "render-unknown"


def test_local_rate_limit_ignores_edge_header(monkeypatch):
    monkeypatch.delenv("RENDER", raising=False)
    request = Request(
        {
            "type": "http",
            "client": ("127.0.0.1", 1234),
            "headers": [(b"cf-connecting-ip", b"198.51.100.20")],
        }
    )
    assert client_address(request) == "127.0.0.1"
