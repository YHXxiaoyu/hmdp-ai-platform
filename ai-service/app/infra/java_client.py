"""调用 Java 内部接口。

Python 不直连 MySQL，业务数据一律走这里；
请求头 X-Internal-Token 是 Java 侧 InternalTokenInterceptor 校验的凭据。
"""

import logging

import httpx

from app.core.config import settings

logger = logging.getLogger(__name__)


class JavaClient:
    def __init__(self) -> None:
        self._client = httpx.AsyncClient(
            base_url=settings.java_base_url,
            timeout=httpx.Timeout(5.0),
        )

    async def get_shop(self, shop_id: int) -> dict:
        resp = await self._client.get(
            f"/internal/v1/shop/{shop_id}",
            headers={"X-Internal-Token": settings.internal_token},
        )
        resp.raise_for_status()
        payload = resp.json()
        if not payload.get("success"):
            raise RuntimeError(payload.get("errorMsg") or "Java 返回失败")
        return payload["data"]

    async def close(self) -> None:
        await self._client.aclose()


java_client = JavaClient()