"""Milvus 封装：连通性检查、写入、检索。

⚠️ 关键点：Milvus 是「多库」结构，hmdp_doc 建在 hmdp 库里。
客户端必须在**构造时**就带 db_name，否则所有操作都会落到 default 库——
表现出来就是「连接正常、ping 成功，但一条数据都查不到」。
"""

import logging
import time

from pymilvus import MilvusClient

from app.core.config import settings

logger = logging.getLogger(__name__)

# 只认这四种，调用方传别的类型一律忽略（防止拼进 filter 表达式）
KNOWN_DOC_TYPES = {"shop", "blog", "comment", "voucher"}


class MilvusStore:
    def __init__(self) -> None:
        self._client: MilvusClient | None = None
        self._ok: bool = False
        self._checked_at: float = 0.0

    @property
    def client(self) -> MilvusClient:
        if self._client is None:
            self._client = MilvusClient(
                uri=f"http://{settings.milvus_host}:{settings.milvus_port}",
                db_name=settings.milvus_database,  # ← 少了这行就会连到 default 库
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
            self.client.list_collections()
            self._ok = True
        except Exception:
            logger.warning("Milvus 不可用", exc_info=True)
            self._ok = False

        self._checked_at = now
        return self._ok

    # ┈┈┈┈┈┈ 写入 ┈┈┈┈┈┈

    def insert(self, rows: list[dict]) -> int:
        """批量写入。rows 里不要带 id，那是 autoID 由 Milvus 生成。"""
        if not rows:
            return 0
        result = self.client.insert(
            collection_name=settings.milvus_collection,
            data=rows,
        )
        return int(result.get("insert_count", len(rows)))

    def delete_by_type(self, doc_type: str) -> None:
        """按 doc_type 清空，重灌前调用，保证幂等。"""
        self.client.delete(
            collection_name=settings.milvus_collection,
            filter=f'doc_type == "{doc_type}"',
        )

    # ┈┈┈┈┈┈ 检索 ┈┈┈┈┈┈

    def search(
        self,
        vector: list[float],
        *,
        top_k: int = 5,
        shop_id: int | None = None,
        doc_types: list[str] | None = None,
    ) -> list[dict]:
        """向量检索。COSINE 下 distance 越大越相似。"""
        expr = self._build_filter(shop_id, doc_types)
        raw = self.client.search(
            collection_name=settings.milvus_collection,
            data=[vector],
            filter=expr,
            limit=top_k,
            output_fields=["shop_id", "doc_type", "content"],
            search_params={"metric_type": "COSINE", "params": {"ef": 64}},
        )

        hits: list[dict] = []
        for item in (raw[0] if raw else []):
            entity = item.get("entity", {})
            hits.append({
                "score": round(float(item.get("distance", 0)), 4),
                "shopId": entity.get("shop_id"),
                "docType": entity.get("doc_type"),
                "content": entity.get("content"),
            })
        return hits

    def count(self, doc_type: str | None = None) -> int:
        """统计条数，用来验证灌库结果。"""
        res = self.client.query(
            collection_name=settings.milvus_collection,
            filter=f'doc_type == "{doc_type}"' if doc_type else "",
            output_fields=["count(*)"],
        )
        return int(res[0]["count(*)"]) if res else 0

    @staticmethod
    def _build_filter(shop_id: int | None, doc_types: list[str] | None) -> str:
        parts: list[str] = []
        if shop_id is not None:
            # int() 保证拼不进任何 SQL 片段
            parts.append(f"shop_id == {int(shop_id)}")
        if doc_types:
            safe = [t for t in doc_types if t in KNOWN_DOC_TYPES]
            if safe:
                quoted = ", ".join(f'"{t}"' for t in safe)
                parts.append(f"doc_type in [{quoted}]")
        return " and ".join(parts)


milvus_store = MilvusStore()