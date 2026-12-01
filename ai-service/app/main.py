"""FastAPI 入口。

MQ / PG 连接失败不影响 HTTP 启动：/health 仍能返回依赖状态，
Java 侧看到的是「服务在、依赖挂了」，而不是「服务没起来」。
"""

from contextlib import asynccontextmanager
from app.agents.customer_service import build_customer_service_graph
from app.infra.checkpointer import close_checkpointer, init_checkpointer
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from app.infra.embedding import embedding_client
from app.core.config import settings
from app.core.exceptions import ApplicationError
from app.core.logging import configure_logging, get_logger
from app.infra.db import close_pool, init_pool
from app.infra.java_client import java_client
from app.infra.llm import llm_client
from app.infra.milvus_client import milvus_store
from app.mq.broker import broker
from app.core.trace import TraceIdMiddleware
configure_logging()
logger = get_logger(__name__)

@asynccontextmanager
async def lifespan(app: FastAPI):
    try:
        await init_pool()
        logger.info("PostgreSQL 连接池已初始化")
    except Exception:
        logger.exception("PostgreSQL 连接失败，依赖数据库的技能将不可用")

    try:
        await broker.start()
    except Exception:
        logger.exception("RabbitMQ 连接失败，服务继续以 HTTP 模式启动")

    try:
        checkpointer = await init_checkpointer()
        app.state.agent = build_customer_service_graph(checkpointer)
        logger.info("智能客服图已初始化")
    except Exception:
        logger.exception("初始化客服图失败，/agent/chat 将不可用")
        app.state.agent = None
    yield

    await broker.stop()
    await java_client.close()
    await llm_client.close()
    await embedding_client.close()
    await close_pool()
    await close_checkpointer()
    logger.info("应用已关闭")


app = FastAPI(title=settings.app_name, version="0.2.0", lifespan=lifespan)
app.add_middleware(TraceIdMiddleware)
from app.modules.debug.router import router as debug_router  # noqa: E402
from app.modules.skill.router import router as skill_router  # noqa: E402
from app.modules.rag.router import router as rag_router  # noqa: E402
from app.modules.chat.router import router as chat_router  # noqa: E402

app.include_router(chat_router)
app.include_router(rag_router)
app.include_router(debug_router)
app.include_router(skill_router)


# ┈┈┈┈┈┈ 位置：三个异常处理器都放这里（app 创建之后即可）┈┈┈┈┈┈


@app.exception_handler(ApplicationError)
async def handle_application_error(request: Request, exc: ApplicationError):
    """业务可预期错误：400（SkillError）或 502（DownstreamError）。"""
    logger.warning(
        "业务异常 %s %s -> %d: %s",
        request.method,
        request.url.path,
        exc.status_code,
        exc.message,
    )
    return JSONResponse(
        status_code=exc.status_code,
        content={"success": False, "errorMsg": exc.message},
    )


@app.exception_handler(RequestValidationError)
async def handle_validation_error(request: Request, exc: RequestValidationError):
    """请求体校验失败：422，同样返回统一错误体。"""

    # 注意：不要直接返回 exc.errors()，
    # 它的 ctx 里可能带 ValueError 等无法 JSON 序列化的对象
    errors = exc.errors()
    first = errors[0] if errors else {}
    loc = ".".join(str(x) for x in first.get("loc", []))
    msg = first.get("msg", "参数校验失败")

    logger.warning("参数校验失败 %s %s: %s %s", request.method, request.url.path, loc, msg)
    return JSONResponse(
        status_code=422,
        content={"success": False, "errorMsg": f"参数校验失败: {loc} {msg}"},
    )


@app.exception_handler(Exception)
async def handle_unexpected_error(request: Request, exc: Exception):
    """未预期错误：500，细节只进日志，不返回给调用方。"""
    logger.exception("未预期异常 %s %s", request.method, request.url.path)
    return JSONResponse(
        status_code=500,
        content={"success": False, "errorMsg": "服务内部错误"},
    )


@app.get("/health", summary="健康检查")
async def health() -> dict:
    import asyncio

    milvus_ok = await asyncio.to_thread(milvus_store.ping)
    return {
        "status": "ok",
        "service": settings.app_name,
        "dependencies": {
            "rabbitmq": "up" if broker.connected else "down",
            "milvus": "up" if milvus_ok else "down",
        },
    }


if __name__ == "__main__":
    import uvicorn

    uvicorn.run(
        "app.main:app",
        host=settings.app_host,
        port=settings.app_port,
        reload=True,
        loop="app.core.eventloop:selector_loop_factory",
    )