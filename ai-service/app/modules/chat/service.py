"""会话服务：把用户消息喂给图，把模型吐出的增量转成 SSE。"""

import logging

from fastapi.sse import ServerSentEvent
from langchain_core.messages import AIMessage, AIMessageChunk, HumanMessage
logger = logging.getLogger(__name__)


class ChatService:
    def __init__(self, agent) -> None:
        self.agent = agent

    async def stream(self, thread_id: str, message: str, shop_id: int | None = None):
        """跑一轮对话，边生成边往外推。"""
        config = {"configurable": {"thread_id": thread_id}}
        payload = {"messages": [HumanMessage(content=message)]}

        try:
            # stream_mode="messages" 会把模型产生的 token 逐个吐出来
            async for chunk, metadata in self.agent.astream(
                    payload, config, stream_mode="messages"
            ):
                # 只放行模型说出口的话。
                # 工具返回的是 ToolMessage（一段 JSON），那是给模型看的，
                # 推给用户就成了满屏 JSON。
                if not isinstance(chunk, AIMessageChunk):
                    continue
                text = chunk.content
                if text:
                    yield ServerSentEvent(data=text, event="message")
        except Exception:
            logger.exception("对话执行失败")
            yield ServerSentEvent(
                data="模型服务暂时不可用，请稍后再试。",
                event="error",
            )
            return

        yield ServerSentEvent(data="END", event="done")

    async def history(self, thread_id: str) -> list[dict]:
        """从 checkpoint 还原历史消息。"""
        snapshot = await self.agent.aget_state(
            {"configurable": {"thread_id": thread_id}}
        )
        messages: list[dict] = []
        for message in snapshot.values.get("messages", []):
            if isinstance(message, HumanMessage):
                role = "user"
            elif isinstance(message, AIMessage):
                role = "assistant"
            else:
                continue
            if message.text:
                # 同一轮里模型可能先说一句、再调工具、再说一句，
                # 在 checkpoint 里就是两条 AIMessage。
                # 不合并的话，刷新一次历史，一个气泡就变成两个。
                if role == "assistant" and messages and messages[-1]["role"] == "assistant":
                    messages[-1]["content"] = f"{messages[-1]['content']}\n\n{message.text}"
                    continue
                messages.append({"role": role, "content": message.text})
        return messages

    async def delete(self, thread_id: str) -> None:
        """会话被删除时清掉对应的 checkpoint。"""
        checkpointer = self.agent.checkpointer
        if checkpointer is not None:
            await checkpointer.adelete_thread(thread_id)