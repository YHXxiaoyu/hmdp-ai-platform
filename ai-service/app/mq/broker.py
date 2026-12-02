"""RabbitMQ 连接、拓扑声明与消费。"""

import json
import logging
import time
from urllib.parse import quote

import aio_pika
from aio_pika import DeliveryMode, ExchangeType, Message
from aio_pika.abc import AbstractIncomingMessage

from app.core.config import settings
from app.core.trace import HEADER_CANONICAL, current_trace_id, new_trace_id, trace_context
from app.mq import topology as tp
from app.mq.messages import AiResult, AiSkillMessage

logger = logging.getLogger(__name__)


class Broker:
    def __init__(self) -> None:
        self._connection: aio_pika.RobustConnection | None = None
        self._channel: aio_pika.abc.AbstractRobustChannel | None = None
        self._result_exchange: aio_pika.abc.AbstractExchange | None = None

    @property
    def connected(self) -> bool:
        return self._connection is not None and not self._connection.is_closed

    # ---------- 生命周期 ----------

    async def start(self) -> None:
        """连上 broker 并声明拓扑、开始消费。连接失败由调用方决定是否继续启动。"""
        url = (
            f"amqp://{settings.rabbitmq_user}:{settings.rabbitmq_password}"
            f"@{settings.rabbitmq_host}:{settings.rabbitmq_port}/"
            f"{quote(settings.rabbitmq_vhost, safe='')}"
        )
        self._connection = await aio_pika.connect_robust(url)
        self._channel = await self._connection.channel()
        # 一次只处理一条：大模型任务耗时长，避免把内存打满
        await self._channel.set_qos(prefetch_count=1)

        # 声明拓扑（与 Java 侧完全一致的参数，已存在则跳过）
        skill_exchange = await self._channel.declare_exchange(
            tp.AI_SKILL_EXCHANGE, ExchangeType.TOPIC, durable=True
        )
        self._result_exchange = await self._channel.declare_exchange(
            tp.AI_RESULT_EXCHANGE, ExchangeType.TOPIC, durable=True
        )

        dlx_exchange = await self._channel.declare_exchange(
            tp.AI_DLX, ExchangeType.DIRECT, durable=True
        )
        dlx_queue = await self._channel.declare_queue(tp.AI_DLX_QUEUE, durable=True)
        await dlx_queue.bind(dlx_exchange, routing_key=tp.AI_DEAD_ROUTING)

        # 死信参数必须和 Java 侧一致，否则声明失败
        skill_queue = await self._channel.declare_queue(
            tp.AI_SKILL_QUEUE,
            durable=True,
            arguments={
                "x-dead-letter-exchange": tp.AI_DLX,
                "x-dead-letter-routing-key": tp.AI_DEAD_ROUTING,
            },
        )
        await skill_queue.bind(skill_exchange, routing_key=tp.AI_SKILL_ROUTING)
        await skill_queue.consume(self._on_skill_message)

        logger.info(
            "RabbitMQ 消费者已启动, queue=%s, vhost=%s",
            tp.AI_SKILL_QUEUE,
            settings.rabbitmq_vhost,
        )

    async def stop(self) -> None:
        if self._connection is not None and not self._connection.is_closed:
            await self._connection.close()
            logger.info("RabbitMQ 连接已关闭")

    # ---------- 消费 ----------

    async def _on_skill_message(self, message: AbstractIncomingMessage) -> None:
        """整条消息的处理都包在 trace 上下文里，日志才能和 Java 侧对上。"""
        with trace_context(self._extract_trace_id(message)):
            started = time.perf_counter()

            # 1. 解析失败：进死信队列，不让坏消息卡住队列
            try:
                payload = json.loads(message.body)
                msg = AiSkillMessage.model_validate(payload)
            except Exception:
                logger.exception("消息解析失败，转死信队列")
                await message.reject(requeue=False)
                return

            logger.info(
                "收到任务, messageId=%s, taskId=%s, skillCode=%s",
                msg.message_id,
                msg.task_id,
                msg.skill_code,
            )

            # 2. 业务处理（技能内部已有重试与降级，这里只兜意外）
            try:
                result = await self._handle(msg, started)
            except Exception as exc:
                logger.exception("处理任务失败, messageId=%s", msg.message_id)
                result = AiResult(
                    messageId=msg.message_id,
                    taskId=msg.task_id,
                    skillCode=msg.skill_code,
                    status="failed",
                    error=str(exc),
                    latencyMs=self._elapsed_ms(started),
                )

            # 3. 回传结果，成功后才 ack
            try:
                await self._publish_result(result)
                await message.ack()
            except Exception:
                logger.exception("结果回传失败，转死信队列, messageId=%s", msg.message_id)
                await message.reject(requeue=False)

    @staticmethod
    def _extract_trace_id(message: AbstractIncomingMessage) -> str:
        """优先消息头，其次消息体，最后自己生成一个。"""
        headers = message.headers or {}
        for key in (HEADER_CANONICAL, HEADER_CANONICAL.lower()):
            value = headers.get(key)
            if value:
                return str(value)
        try:
            payload = json.loads(message.body)
            value = payload.get("traceId") or payload.get("trace_id")
            if value:
                return str(value)
        except Exception:
            pass
        return new_trace_id()

    async def _handle(self, msg: AiSkillMessage, started: float) -> AiResult:
        """probe 原样回显；其它技能走和 HTTP 入口同一个执行器。"""

        if msg.skill_code == tp.SKILL_PROBE:
            content = str(msg.params.get("content", ""))
            return AiResult(
                messageId=msg.message_id,
                skillCode=msg.skill_code,
                status="success",
                text=f"echo: {content}",
                latencyMs=self._elapsed_ms(started),
            )

        # 延迟导入，避免 broker 和 skill 模块循环依赖
        from app.modules.skill.service import SkillError, run_skill

        try:
            data = await run_skill(msg.skill_code, msg.params)
        except SkillError as exc:
            return AiResult(
                messageId=msg.message_id,
                taskId=msg.task_id,
                skillCode=msg.skill_code,
                status="failed",
                error=str(exc),
                latencyMs=self._elapsed_ms(started),
            )

        return AiResult(
            messageId=msg.message_id,
            taskId=msg.task_id,
            skillCode=msg.skill_code,
            status="degraded" if data["degraded"] else "success",
            content=data["content"],
            text=data["text"],
            tokens=data["tokens"],
            latencyMs=data["latencyMs"],
            degraded=data["degraded"],
            error=data["error"],
        )

    async def _publish_result(self, result: AiResult) -> None:
        if self._result_exchange is None:
            raise RuntimeError("RabbitMQ 未连接，无法回传结果")

        # by_alias=True：输出 camelCase，Java 才认得
        body = result.model_dump_json(by_alias=True, exclude_none=True).encode("utf-8")
        routing_key = f"ai.result.{result.skill_code or 'unknown'}"

        headers: dict[str, str] = {}
        trace_id = current_trace_id()
        if trace_id:
            headers[HEADER_CANONICAL] = trace_id

        await self._result_exchange.publish(
            Message(
                body=body,
                content_type="application/json",
                delivery_mode=DeliveryMode.PERSISTENT,
                headers=headers,
            ),
            routing_key=routing_key,
        )

    @staticmethod
    def _elapsed_ms(started: float) -> int:
        return int((time.perf_counter() - started) * 1000)


broker = Broker()