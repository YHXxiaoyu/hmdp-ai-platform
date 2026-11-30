"""日志配置：统一格式，方便和 Java 侧日志对照排查。"""

import logging
import sys


def configure_logging(level: str = "INFO") -> None:
    # Windows 控制台默认 GBK，中文日志会乱码；强制 stdout 用 UTF-8
    try:
        sys.stdout.reconfigure(encoding="utf-8")
        sys.stderr.reconfigure(encoding="utf-8")
    except Exception:
        pass

    logging.basicConfig(
        level=getattr(logging, level.upper(), logging.INFO),
        format="%(asctime)s %(levelname)-5s [%(name)s] : %(message)s",
        datefmt="%Y-%m-%d %H:%M:%S",
        stream=sys.stdout,
        force=True,
    )


def get_logger(name: str) -> logging.Logger:
    return logging.getLogger(name)