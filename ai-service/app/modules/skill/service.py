"""技能执行：渲染模板 → 调模型 → 解析校验 → 重试 → 降级 → 记账。"""

import json
import logging
import re
import time
import uuid

import asyncpg
import httpx
from jsonschema import ValidationError, validate

from app.core.config import settings
from app.core.exceptions import ApplicationError, DownstreamError
from app.infra.llm import llm_client
from app.modules.skill import repository

logger = logging.getLogger(__name__)


class SkillError(ApplicationError):
    """技能不存在 / 参数缺失等可预期错误（400）。"""


def _extract_json(text: str) -> str:
    """模型常把 JSON 包在 ```json 里或前后带解释，这里尽量抠出来。"""
    text = text.strip()
    if text.startswith("```"):
        text = re.sub(r"^```[a-zA-Z]*\s*", "", text)
        text = re.sub(r"\s*```$", "", text).strip()

    start, end = text.find("{"), text.rfind("}")
    if start != -1 and end > start:
        return text[start : end + 1]
    return text


_PLACEHOLDER = re.compile(r"\$\{([A-Za-z_][A-Za-z0-9_]*)\}")


def _render(template: str, params: dict) -> str:
    """把 ${name} 换成参数值。用 $ 而不是 {}，避免和 JSON 字面量冲突。"""

    def repl(match: re.Match) -> str:
        key = match.group(1)
        if key not in params:
            raise SkillError(f"缺少参数: {key}")
        return str(params[key])

    return _PLACEHOLDER.sub(repl, template)
async def run_skill(skill_code: str, params: dict) -> dict:
    started = time.perf_counter()
    message_id = str(uuid.uuid4())

    # ┈┈┈┈┈┈ 位置 ①：读技能配置（网络调用，可能 PG 挂了）┈┈┈┈┈┈
    try:
        skill = await repository.get_skill(skill_code)
    except (asyncpg.PostgresError, OSError) as exc:
        raise DownstreamError(f"读取技能配置失败: {exc}") from exc

    if skill is None or not skill["enabled"]:
        raise SkillError(f"技能不存在或已禁用: {skill_code}")

    model = skill["model"] if skill["model"] and skill["model"] != "default" else settings.model_name
    user_prompt = _render(skill["user_template"], params)

    parsed: dict | None = None
    raw = ""
    tokens_prompt = tokens_completion = 0
    last_error: str | None = None

    for attempt in range(2):
        # ┈┈┈┈┈┈ 位置 ②：调模型（网络调用，可能超时/5xx）┈┈┈┈┈┈
        try:
            llm = await llm_client.chat(
                system=skill["system_prompt"],
                user=user_prompt,
                model=model,
                temperature=float(skill["temperature"]),
                max_tokens=int(skill["max_tokens"]),
            )
        except httpx.HTTPError as exc:
            raise DownstreamError(f"模型调用失败: {exc}") from exc

        raw = llm.content
        tokens_prompt += llm.prompt_tokens
        tokens_completion += llm.completion_tokens

        # 这一段是「输出质量」问题，属于可恢复错误，留在内部重试
        try:
            data = json.loads(_extract_json(raw))
            if skill["output_schema"]:
                validate(instance=data, schema=skill["output_schema"])
            parsed = data
            break
        except (json.JSONDecodeError, ValidationError) as exc:
            last_error = str(exc)
            logger.warning("技能输出不合格(第 %d 次): %s", attempt + 1, exc)
            user_prompt = (
                _render(skill["user_template"], params)
                + f"\n\n上一次输出不符合要求：{exc}\n请严格只输出合法 JSON，不要任何解释。"
            )

    latency_ms = int((time.perf_counter() - started) * 1000)
    degraded = parsed is None
    status = "degraded" if degraded else "success"
    # 重试成功时 error 置空，避免把第一次的失败写进成功记录
    error_for_log = None if parsed is not None else last_error

    # ┈┈┈┈┈┈ 位置 ③：写调用日志（网络调用，失败不拖垮业务）┈┈┈┈┈┈
    try:
        await repository.insert_call_log(
            message_id=message_id,
            skill_code=skill_code,
            status=status,
            tokens_prompt=tokens_prompt,
            tokens_completion=tokens_completion,
            latency_ms=latency_ms,
            error=error_for_log,
        )
    except (asyncpg.PostgresError, OSError):
        logger.exception("写调用日志失败, messageId=%s", message_id)

    return {
        "messageId": message_id,
        "skillCode": skill_code,
        "content": parsed,
        "raw": raw,
        "text": skill["fallback_text"] if degraded else None,
        "degraded": degraded,
        "tokens": {"prompt": tokens_prompt, "completion": tokens_completion},
        "latencyMs": latency_ms,
        "error": error_for_log,
    }