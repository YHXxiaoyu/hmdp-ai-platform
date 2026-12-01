"""跨语言消息契约。

字段名必须和 Java 侧 com.hmdp.domain.dto.mq.* 对齐：
线上是 camelCase，Python 代码里用 snake_case，靠 alias 映射。
改字段时两边一起改，并同步 docs/data-design.md 第 5 节。
"""

from pydantic import BaseModel, ConfigDict, Field


class AiSkillMessage(BaseModel):
    """Java → Python：AI 任务。对应 Java 的探测消息 / 技能调用消息。"""

    model_config = ConfigDict(populate_by_name=True, extra="ignore")

    message_id: str = Field(alias="messageId")
    skill_code: str = Field(alias="skillCode")
    task_id: int | None = Field(default=None, alias="taskId")
    user_id: int | None = Field(default=None, alias="userId")
    params: dict = Field(default_factory=dict)
    trace_id: str | None = Field(default=None, alias="traceId")


class AiResult(BaseModel):
    """Python → Java：处理结果。对应 Java 的 AiResultMessage。"""

    model_config = ConfigDict(populate_by_name=True, extra="ignore")

    message_id: str = Field(alias="messageId")
    task_id: int | None = Field(default=None, alias="taskId")
    skill_code: str | None = Field(default=None, alias="skillCode")
    status: str
    # 结构化结果（技能输出解析后的 JSON）
    content: dict | None = None
    # 降级时的兜底文本；probe 的回显也放这里
    text: str | None = None
    tokens: dict[str, int] | None = None
    latency_ms: int | None = Field(default=None, alias="latencyMs")
    degraded: bool = False
    error: str | None = None