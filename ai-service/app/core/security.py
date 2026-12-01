"""内部接口鉴权：和 Java 的 X-Internal-Token 同一套。"""

import hmac

from fastapi import Header

from app.core.config import settings
from app.core.exceptions import ApplicationError


async def require_internal_token(
    x_internal_token: str = Header(default="", alias="X-Internal-Token"),
) -> None:
    expected = settings.internal_token or ""
    if not expected or not hmac.compare_digest(x_internal_token, expected):
        raise ApplicationError("内部接口鉴权失败", status_code=401)