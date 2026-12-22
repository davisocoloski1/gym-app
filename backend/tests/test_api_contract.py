from app.main import app


def test_openapi_authentication_and_sync_contract() -> None:
    schema = app.openapi()
    public = {
        "/api/v1/health",
        "/api/v1/health/db",
        "/api/v1/auth/register",
        "/api/v1/auth/login",
        "/api/v1/auth/refresh",
    }
    for path, methods in schema["paths"].items():
        if path not in public:
            for operation in methods.values():
                assert {"HTTPBearer": []} in operation["security"], path
    paths = schema["paths"]
    assert {"200", "201", "409"} <= paths["/api/v1/sessions/sync"]["post"][
        "responses"
    ].keys()
    assert {"200", "201", "409"} <= paths["/api/v1/users/me/body-measurements"]["post"][
        "responses"
    ].keys()
    photo = paths["/api/v1/validation/photos"]["post"]
    assert {"200", "202", "409", "413", "415", "429"} <= photo["responses"].keys()
    assert "multipart/form-data" in photo["requestBody"]["content"]
