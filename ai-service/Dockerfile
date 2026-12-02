# Python AI 服务：uv 官方镜像自带 Python 3.14 和 uv
#
# uv.lock 一起拷进去，保证容器里的依赖版本和本地完全一致。

FROM ghcr.io/astral-sh/uv:python3.14-bookworm-slim
WORKDIR /app

ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy \
    PYTHONUNBUFFERED=1

# 先装依赖（只依赖 pyproject + lock，源码改动不影响这层缓存）
COPY pyproject.toml uv.lock ./
RUN uv sync --frozen --no-dev

COPY app ./app
ENV PATH="/app/.venv/bin:$PATH"

EXPOSE 8000

# --loop 指定 SelectorEventLoop：
# Windows 本地是 psycopg 硬要求；Linux 默认就是它，写在这里也安全。
CMD ["python", "-m", "uvicorn", "app.main:app", \
     "--host", "0.0.0.0", "--port", "8000", \
     "--loop", "app.core.eventloop:selector_loop_factory"]
