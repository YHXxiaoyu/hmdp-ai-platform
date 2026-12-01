"""LangGraph 的 PostgreSQL checkpointer。

每一轮的对话消息、检索结果都存在 PG 里，
服务重启后同一个 thread_id 还能接着聊。
"""

from langgraph.checkpoint.postgres.aio import AsyncPostgresSaver
from psycopg.conninfo import make_conninfo
from psycopg.rows import dict_row
from psycopg_pool import AsyncConnectionPool

from app.core.config import settings
from app.core.logging import get_logger

logger = get_logger(__name__)

_pool: AsyncConnectionPool | None = None


def _conninfo() -> str:
    # 用 make_conninfo 而不是手拼字符串：密码里有 @ : / 等字符时手拼会出错
    return make_conninfo(
        host=settings.postgres_host,
        port=settings.postgres_port,
        user=settings.postgres_user,
        password=settings.postgres_password,
        dbname=settings.postgres_database,
    )


async def init_checkpointer() -> AsyncPostgresSaver:
    """初始化连接池和 checkpointer。

    autocommit + prepare_threshold=0 是 LangGraph 的要求，
    少了这两项建表那一步会卡住。
    """
    global _pool

    _pool = AsyncConnectionPool(
        _conninfo(),
        min_size=1,
        max_size=5,
        kwargs={
            "autocommit": True,
            "prepare_threshold": 0,
            "row_factory": dict_row,
        },
        open=False,
    )
    await _pool.open()
    await _pool.wait()

    checkpointer = AsyncPostgresSaver(_pool)
    await checkpointer.setup()  # 第一次会自动建 checkpoint* 表
    logger.info("Checkpointer 初始化完成")
    return checkpointer


async def close_checkpointer() -> None:
    global _pool
    if _pool is not None:
        await _pool.close()
        _pool = None
    logger.info("Checkpointer 连接池已关闭")