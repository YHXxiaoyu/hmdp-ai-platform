"""全量灌库脚本。

跑之前确认 Java（8083）、Milvus 都起着：

    cd ai-service
    .venv/Scripts/python.exe scripts/ingest_rag.py
"""

import asyncio
import sys
from pathlib import Path

# 让脚本能 import 到 app 包（脚本目录不是项目根）
sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app.core.logging import configure_logging  # noqa: E402
from app.infra.embedding import embedding_client  # noqa: E402
from app.infra.java_client import java_client  # noqa: E402
from app.modules.rag import service  # noqa: E402


async def main() -> None:
    configure_logging()
    try:
        result = await service.ingest()
        print("入库完成：", result)
    finally:
        await java_client.close()
        await embedding_client.close()


if __name__ == "__main__":
    asyncio.run(main())
