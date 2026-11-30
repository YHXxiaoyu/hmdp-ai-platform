"""Milvus 封装。

Phase 1 只做连通性检查；Phase 3 在这里补切分、embedding、写入与检索。
连接懒加载：Milvus 没起来时应用仍能启动。
"""

import logging
import time

from pymilvus import MilvusClient

from app.core.config import settings

logger = logging.getLogger(__name__)


class MilvusStore:
    def __init__(self) -> None:
        self._client: MilvusClient | None = None
        self._ok: bool = False
        self._checked_at: float = 0.0

    @property
    def client(self) -> MilvusClient:
        if self._client is None:
            self._client = MilvusClient(
                uri=f"http://{settings.milvus_host}:{settings.milvus_port}"
            )
        return self._client

    def ping(self, ttl: float = 30.0) -> bool:
        """带缓存的连通性检查。

        Milvus 首连可能要好几秒，不能每次 /health 都真连一次——
        否则 Java 侧 5 秒超时会误判 AI 服务挂了。
        """
        now = time.monotonic()
        if now - self._checked_at < ttl:
            return self._ok

        try:
            self.client.list_collections(db_name=settings.milvus_database)
            self._ok = True
        except Exception:
            logger.warning("Milvus 不可用", exc_info=True)
            self._ok = False

        self._checked_at = now
        return self._ok


milvus_store = MilvusStore()