"""技能配置读取与调用日志写入。"""

import json

from app.infra.db import get_pool


async def get_skill(code: str) -> dict | None:
    row = await get_pool().fetchrow(
        """
        SELECT code, name, system_prompt, user_template, output_schema,
               fallback_text, model, temperature, max_tokens, enabled
        FROM ai_skill
        WHERE code = $1
        """,
        code,
    )
    if row is None:
        return None

    skill = dict(row)
    # asyncpg 默认把 jsonb 解成字符串，这里转成 dict 给 jsonschema 用
    if isinstance(skill["output_schema"], str):
        skill["output_schema"] = json.loads(skill["output_schema"])
    return skill


async def insert_call_log(
    *,
    message_id: str,
    skill_code: str,
    status: str,
    tokens_prompt: int,
    tokens_completion: int,
    latency_ms: int,
    error: str | None,
) -> None:
    await get_pool().execute(
        """
        INSERT INTO ai_call_log
            (message_id, skill_code, status, tokens_prompt, tokens_completion, latency_ms, error)
        VALUES ($1, $2, $3, $4, $5, $6, $7)
        ON CONFLICT (message_id) DO NOTHING
        """,
        message_id,
        skill_code,
        status,
        tokens_prompt,
        tokens_completion,
        latency_ms,
        error,
    )