"""RabbitMQ 拓扑常量。

⚠️ 必须和 Java 侧 com.hmdp.config.RabbitMqConfig 一字不差：
队列参数（durable、死信路由）任何一项不同，声明都会报 PRECONDITION_FAILED。
"""

AI_SKILL_EXCHANGE = "ai.skill.exchange"
AI_SKILL_QUEUE = "ai.skill.queue"
AI_SKILL_ROUTING = "ai.skill.*"

AI_RESULT_EXCHANGE = "ai.result.exchange"
AI_RESULT_ROUTING = "ai.result.*"

AI_DLX = "ai.dlx"
AI_DLX_QUEUE = "ai.dlx.queue"
AI_DEAD_ROUTING = "ai.dead"

# Phase 1 的探针技能编码
SKILL_PROBE = "probe"