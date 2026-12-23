from uuid import uuid4

import pytest

from tests.helpers import bearer, login, register

URL = "/api/v1/users/me/motivational-messages"


@pytest.mark.integration
def test_ordered_messages_and_account_isolation(auth_client) -> None:
    client, _ = auth_client
    first = bearer(login(client, register(client)))
    second = bearer(login(client, register(client)))
    assert client.get(URL).status_code == 401
    assert client.put(URL, json={"messages": []}).status_code == 401
    assert client.get(URL, headers=first).json() == {"messages": []}
    messages = [{"id": str(uuid4()), "text": word} for word in ("Vamos!", "Força!")]
    data = {"messages": messages}
    assert client.put(URL, json=data, headers=first).json() == data
    assert client.get(URL, headers=second).json() == {"messages": []}
    changed = {"messages": [messages[1], {**messages[0], "text": "Treine!"}]}
    for _ in range(2):
        assert client.put(URL, json=changed, headers=first).json() == changed
    assert client.get(URL, headers=first).json() == changed
    for invalid in [
        messages * 8,
        [messages[0], messages[0]],
        [{**messages[0], "text": " " * 2}],
        [{**messages[0], "text": "a" * 201}],
    ]:
        assert (
            client.put(URL, json={"messages": invalid}, headers=first).status_code
            == 422
        )
    assert client.get(URL, headers=first).json() == changed
    assert client.put(URL, json={"messages": []}, headers=first).json() == {
        "messages": []
    }
