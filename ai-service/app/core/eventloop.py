"""Windows 上的事件循环选择。

psycopg 3 的异步模式不支持 Windows 默认的 ProactorEventLoop，
而 LangGraph 的 PostgreSQL checkpointer 依赖 psycopg。

uvicorn 的 `--loop 模块:函数` 是个「循环工厂」：
它会把它直接当作工厂使用，调用一次，返回值必须是事件循环实例。
（只有内置的 asyncio / uvloop 才会额外传 use_subprocess 参数，自定义的不传。）
"""

import asyncio
import selectors


def selector_loop_factory() -> asyncio.AbstractEventLoop:
    """返回一个基于 select() 的事件循环。

    Windows 上 asyncio 默认建 ProactorEventLoop，psycopg 不认；
    显式指定 SelectSelector。Linux 上本来就是 epoll，这行等于没有副作用。
    """
    return asyncio.SelectorEventLoop(selectors.SelectSelector())
