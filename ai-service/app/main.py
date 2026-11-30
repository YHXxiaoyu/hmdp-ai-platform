"""FastAPI 入口。

MQ 连接失败不影响 HTTP 启动：这样 /health 仍然能返回 down，
Java 侧看到的是「服务在、依赖挂了」，而不是「服务没起来」。
"""

from contextlib import asynccontextmanager

from fastapi import FastAPI
import asyncio  # 文件顶部加
from app.core.config import settings
from app.core.logging import configure_logging, get_logger
from app.infra.java_client import java_client
from app.infra.milvus_client import milvus_store
from app.mq.broker import broker

configure_logging()
logger = get_logger(__name__)


@asynccontextmanager
async def lifespan(app: FastAPI):
    try:
        await broker.start()
    except Exception:
        logger.exception("RabbitMQ 连接失败，服务继续以 HTTP 模式启动")

    yield

    await broker.stop()
    await java_client.close()
    logger.info("应用已关闭")


app = FastAPI(title=settings.app_name, version="0.1.0", lifespan=lifespan)

# 调试接口（Phase 1 用，之后可移除）
from app.modules.debug.router import router as debug_router  # noqa: E402

app.include_router(debug_router)


@app.get("/health", summary="健康检查")
async def health() -> dict:
    milvus_ok = await asyncio.to_thread(milvus_store.ping)   # ← 改这一行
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
    )