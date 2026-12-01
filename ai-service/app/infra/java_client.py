"""调用 Java 内部接口。

Python 不直连 MySQL，业务数据一律走这里；
请求头 X-Internal-Token 是 Java 侧 InternalTokenInterceptor 校验的凭据。
"""

import logging

import httpx

from app.core.config import settings
from app.core.trace import current_trace_id, new_trace_id
logger = logging.getLogger(__name__)


class JavaClient:
    def __init__(self) -> None:
        self._client = httpx.AsyncClient(
            base_url=settings.java_base_url,
            timeout=httpx.Timeout(10.0),
        )

    async def _get(self, path: str, params: dict | None = None):
        """统一处理鉴权头 + Result 拆壳，各方法只管传路径。"""
        resp = await self._client.get(
            path,
            params=params,
            headers={
                "X-Internal-Token": settings.internal_token,
                # 把上游的 traceId 传回去，Java 那边 grep 同一个 id 就能串起来
                "X-Trace-Id": current_trace_id() or new_trace_id(),
            },
        )
        resp.raise_for_status()
        payload = resp.json()
        if not payload.get("success"):
            raise RuntimeError(payload.get("errorMsg") or "Java 返回失败")
        return payload["data"]

    # ┈┈┈┈┈┈ 单条查询 ┈┈┈┈┈┈

    async def get_shop(self, shop_id: int) -> dict:
        return await self._get(f"/internal/v1/shop/{shop_id}")

    async def get_blog(self, blog_id: int) -> dict:
        return await self._get(f"/internal/v1/blogs/{blog_id}")

    # ┈┈┈┈┈┈ 游标分页（灌库用）┈┈┈┈┈┈

    async def list_shops(self, after_id: int = 0, size: int = 100) -> list[dict]:
        return await self._get("/internal/v1/shops", {"afterId": after_id, "size": size})

    async def list_blogs(self, after_id: int = 0, size: int = 100) -> list[dict]:
        return await self._get("/internal/v1/blogs", {"afterId": after_id, "size": size})

    async def list_comments(self, blog_id: int, limit: int = 20) -> list[dict]:
        return await self._get(
            f"/internal/v1/blogs/{blog_id}/comments", {"limit": limit}
        )

    async def list_vouchers(self, shop_id: int) -> list[dict]:
        return await self._get(f"/internal/v1/shops/{shop_id}/vouchers")

    async def close(self) -> None:
        await self._client.aclose()


java_client = JavaClient()