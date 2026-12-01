from fastapi import APIRouter, Depends, Request
from fastapi.sse import EventSourceResponse

from app.core.exceptions import ApplicationError
from app.core.security import require_internal_token
from app.modules.chat.schema import ChatRequest
from app.modules.chat.service import ChatService

router = APIRouter(
    prefix="/internal/v1/agent",
    tags=["agent"],
    dependencies=[Depends(require_internal_token)],
)


def _get_agent(request: Request):
    """图没初始化成功时给个明确错误，而不是让请求在 None 上崩。"""
    agent = getattr(request.app.state, "agent", None)
    if agent is None:
        raise ApplicationError("智能客服未就绪", status_code=503)
    return agent


@router.post("/chat", response_class=EventSourceResponse)
async def chat(req: ChatRequest, request: Request):
    service = ChatService(_get_agent(request))
    async for event in service.stream(req.thread_id, req.message, req.shop_id):
        yield event


@router.get("/threads/{thread_id}/messages")
async def chat_history(thread_id: str, request: Request) -> dict:
    service = ChatService(_get_agent(request))
    return {"success": True, "data": await service.history(thread_id)}


@router.delete("/threads/{thread_id}", status_code=204)
async def delete_thread(thread_id: str, request: Request) -> None:
    service = ChatService(_get_agent(request))
    await service.delete(thread_id)