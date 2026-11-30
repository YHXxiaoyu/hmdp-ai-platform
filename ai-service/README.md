# ai-service · AI 服务

Java 管业务，Python 管 AI。本服务负责 AI 技能编排、Agent、RAG。

## 启动

```bash
cd ai-service
uv sync
cp .env.example .env      # 填 INTERNAL_TOKEN（要和 Java 侧一致）
uv run uvicorn app.main:app --port 8000 --reload