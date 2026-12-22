from types import SimpleNamespace

from app.validation import provider
from app.validation.schemas import PhotoAssessment


def test_openai_adapter_uses_structured_output_without_storage(monkeypatch) -> None:
    captured = {}

    def parse(**kwargs):
        captured.update(kwargs)
        return SimpleNamespace(
            output_parsed=PhotoAssessment(
                status="approved", reason="Imagem compatível."
            )
        )

    client = SimpleNamespace(responses=SimpleNamespace(parse=parse))
    monkeypatch.setattr(provider, "get_client", lambda: client)
    result = provider.analyze_photo(b"jpeg", "Interior de academia.", "gpt-6-luna")
    assert result.status == "approved"
    assert captured["model"] == "gpt-6-luna"
    assert captured["store"] is False
    assert captured["reasoning"] == {"effort": "none"}
    assert captured["text_format"] == PhotoAssessment
    assert captured["input"][0]["content"][1]["image_url"].startswith(
        "data:image/jpeg;base64,"
    )
