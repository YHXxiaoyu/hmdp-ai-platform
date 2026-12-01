"""文本向量化：走 DashScope 的 OpenAI 兼容 /embeddings 接口。

为什么单独写而不复用 llm.py：
chat 和 embeddings 是两个不同的端点、不同的模型、不同的限流规则，
塞进一个类只会让两边都变难改。
"""

import logging

import httpx

from app.core.config import settings
from app.core.exceptions import ConfigError, DownstreamError

logger = logging.getLogger(__name__)


class EmbeddingClient:
    def __init__(self) -> None:
        self._client = httpx.AsyncClient(timeout=httpx.Timeout(30.0))

    @property
    def _api_key(self) -> str:
        # DashScope 的 key 同时能调 chat 和 embedding，留空就复用
        return settings.embedding_api_key or settings.model_api_key

    async def embed(self, texts: list[str]) -> list[list[float]]:
        """把一批文本转成向量，返回顺序和输入严格一致。"""
        if not texts:
            return []

        key = self._api_key
        if not key or key == "change-me":
            raise ConfigError("未配置 EMBEDDING_API_KEY / MODEL_API_KEY")

        vectors: list[list[float]] = []
        batch_size = settings.embedding_batch_size

        # DashScope 单次最多 10 条，必须分批
        for start in range(0, len(texts), batch_size):
            batch = texts[start : start + batch_size]
            resp = await self._client.post(
                f"{settings.embedding_base_url.rstrip('/')}/embeddings",
                headers={"Authorization": f"Bearer {key}"},
                json={
                    "model": settings.embedding_model,
                    "input": batch,
                    "dimensions": settings.embedding_dim,
                },
            )
            if resp.status_code >= 400:
                raise DownstreamError(
                    f"embedding 调用失败 {resp.status_code}: {resp.text[:200]}"
                )

            data = resp.json()
            # 协议保证 data 是乱序的，按 index 排回来才不会错位
            items = sorted(data["data"], key=lambda x: x["index"])
            vectors.extend(item["embedding"] for item in items)

        return vectors

    async def close(self) -> None:
        await self._client.aclose()


embedding_client = EmbeddingClient()