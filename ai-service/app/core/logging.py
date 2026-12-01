"""日志配置：统一格式，方便和 Java 侧日志对照排查。"""

import logging
import sys

from app.core.trace import current_trace_id


class TraceIdLogFilter(logging.Filter):
    """把当前请求的 traceId 塞进每条日志记录。

    Java 侧格式是 [%X{traceId:-}]，这里保持同样的位置和写法。
    """

    def filter(self, record: logging.LogRecord) -> bool:
        record.trace_id = current_trace_id() or "-"
        return True


def configure_logging(level: str = "INFO", stream=None) -> None:
    # Windows 控制台默认 GBK，中文日志会乱码；强制 stdout 用 UTF-8
    try:
        sys.stdout.reconfigure(encoding="utf-8")
        sys.stderr.reconfigure(encoding="utf-8")
    except Exception:
        pass

    handler = logging.StreamHandler(stream or sys.stdout)
    handler.setFormatter(logging.Formatter(
        fmt="%(asctime)s %(levelname)-5s [%(trace_id)s] [%(name)s] : %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
    ))
    handler.addFilter(TraceIdLogFilter())

    root = logging.getLogger()
    root.handlers.clear()
    root.addHandler(handler)
    root.setLevel(getattr(logging, level.upper(), logging.INFO))

def get_logger(name: str) -> logging.Logger:
    return logging.getLogger(name)