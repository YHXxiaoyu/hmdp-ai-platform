"""大模型客户端：走 OpenAI 兼容协议，DashScope / DeepSeek 只需改环境变量。"""

import logging
from dataclasses import dataclass
from app.core.exceptions import ConfigError
import httpx

from app.core.config import settings

logger = logging.getLogger(__name__)


@dataclass
class LlmResult:
    content: str
    prompt_tokens: int
    completion_tokens: int


class LlmClient:
    def __init__(self) -> None:
        self._client = httpx.AsyncClient(timeout=httpx.Timeout(settings.model_timeout))

    async def chat(
        self,
        *,
        system: str,
        user: str,
        model: str,
        temperature: float,
        max_tokens: int,
    ) -> LlmResult:
        if not settings.model_api_key or settings.model_api_key == "change-me":
            raise ConfigError("未配置 MODEL_API_KEY，请在 .env 中填写")

        resp = await self._client.post(
            f"{settings.model_base_url.rstrip('/')}/chat/completions",
            headers={"Authorization": f"Bearer {settings.model_api_key}"},
            json={
                "model": model,
                "messages": [
                    {"role": "system", "content": system},
                    {"role": "user", "content": user},
                ],
                "temperature": temperature,
                "max_tokens": max_tokens,
            },
        )
        resp.raise_for_status()
        data = resp.json()
        content = data["choices"][0]["message"]["content"] or ""
        usage = data.get("usage") or {}
        return LlmResult(
            content=content,
            prompt_tokens=int(usage.get("prompt_tokens", 0)),
            completion_tokens=int(usage.get("completion_tokens", 0)),
        )

    async def close(self) -> None:
        await self._client.aclose()


llm_client = LlmClient()