"""联调接口：验证 Python → Java 方向通了。

Phase 1 验收用；Phase 3 有正式的 skill / chat 接口后可以删掉。
"""

import logging

from fastapi import APIRouter, HTTPException

from app.infra.java_client import java_client

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/internal/v1", tags=["debug"])


@router.get("/shop/{shop_id}")
async def debug_get_shop(shop_id: int) -> dict:
    try:
        data = await java_client.get_shop(shop_id)
    except Exception as exc:
        logger.warning("调用 Java 失败: %s", exc)
        raise HTTPException(status_code=502, detail=f"调用 Java 失败: {exc}") from exc
    return {"success": True, "data": data}