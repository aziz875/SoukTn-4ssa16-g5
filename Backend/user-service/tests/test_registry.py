import asyncio
from typing import Any

import pytest

from app.config import Settings
from app.registry import EurekaRegistration


def test_registration_includes_vip_addresses(monkeypatch: pytest.MonkeyPatch) -> None:
    captured: dict[str, Any] = {}

    class FakeResponse:
        def raise_for_status(self) -> None:
            pass

    class FakeAsyncClient:
        def __init__(self, timeout: float) -> None:
            self.timeout = timeout

        async def __aenter__(self) -> "FakeAsyncClient":
            return self

        async def __aexit__(self, exc_type: Any, exc: Any, traceback: Any) -> None:
            pass

        async def post(self, url: str, **kwargs: Any) -> FakeResponse:
            captured["url"] = url
            captured["payload"] = kwargs["json"]
            return FakeResponse()

    monkeypatch.setattr("app.registry.httpx.AsyncClient", FakeAsyncClient)
    registration = EurekaRegistration(
        Settings(
            service_name="USER",
            server_port=8081,
            eureka_server_url="http://localhost:8761/eureka",
        )
    )

    asyncio.run(registration.register())

    instance = captured["payload"]["instance"]
    assert captured["url"] == "http://localhost:8761/eureka/apps/USER"
    assert instance["app"] == "USER"
    assert instance["vipAddress"] == "user"
    assert instance["secureVipAddress"] == "user"
