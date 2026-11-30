# hmdp-ai-platform · AI 智能经营中台

在「黑马点评」基础上二次开发的**双栈 AI 经营中台**：Java 负责业务事务与网关，Python 负责 AI 技能、Agent 与 RAG，两者通过 RabbitMQ 异步解耦、通过内部 Token 接口通信。

> 对外只暴露 Java；Python 不直连业务库。

---

## 架构

```
                 ┌─────────────────────────────┐
   浏览器 / App ──▶│  Java · Spring Boot          │
                 │  业务接口 / 登录态 / 缓存 / 秒杀   │
                 └───────┬─────────────┬───────┘
                         │             │
            HTTP 内部接口 │             │ RabbitMQ
      (X-Internal-Token) │             │
                         ▼             ▼
                 ┌─────────────────────────────┐
                 │  Python · FastAPI            │
                 │  AI 技能 / LangGraph / RAG    │
                 └───────┬─────────────┬───────┘
                         │             │
                         ▼             ▼
                   PostgreSQL       Milvus
                   (会话/日志)      (语义检索)
```

| 层 | 技术 |
|---|---|
| 业务服务 | Java 21 · Spring Boot 3.5 · MyBatis-Plus · Redis · Redisson |
| 消息 | RabbitMQ（confirm / 手动 ack / DLX / 延迟队列） |
| AI 服务 | Python 3.14 · FastAPI · Pydantic v2 · uv |
| Agent / RAG | LangGraph · FastMCP · DashScope Embedding |
| 存储 | MySQL（业务）· PostgreSQL（AI）· Milvus（向量）· Redis（缓存） |

## 目录结构

```
.
├── pom.xml                  Java 业务服务（Maven 根）
├── src/                     业务代码
├── docs/                    设计与阶段记录
├── ai-service/              Python AI 服务（Phase 1 起）
├── deploy/                  Docker Compose、建库脚本、中间件配置
├── .env.example             配置模板（复制为 .env）
└── PLAN.md                  改造总纲与阶段计划
```

## 快速开始

**前置**：JDK 21、Maven 3.9+、Docker（`deploy/` 下起中间件）、uv（Python）

```bash
# 1. 起中间件（MySQL / Redis / RabbitMQ / PostgreSQL / Milvus）
cd deploy && docker compose up -d

# 2. 配置
cp .env.example .env        # 按实际环境填写

# 3. 启动 Java 业务服务
mvn spring-boot:run         # 默认 http://127.0.0.1:8083

# 4. 启动 Python AI 服务（Phase 1 起）
cd ai-service && uv run uvicorn app.main:app --port 8000
```

内部接口调试：

```bash
# 不带 token → 401
curl http://127.0.0.1:8083/internal/v1/shop/1

# 带 token → 业务数据
curl -H "X-Internal-Token: <INTERNAL_TOKEN>" http://127.0.0.1:8083/internal/v1/shop/1
```

## 阶段进度

| 阶段 | 内容 | 状态 |
|---|---|---|
| Phase 0 | 升级 Java 21 / Boot 3.5，修复原项目缺陷 | ✅ |
| Phase 1 | 双栈地基：内部接口、RabbitMQ、Python 骨架 | 🚧 |
| Phase 2 | AI 技能中心（同步摘要 / 异步生成） | ⏳ |
| Phase 3 | RAG + 智能客服 + MCP 工具 | ⏳ |
| Phase 4 | 秒杀迁 RabbitMQ（延迟队列回补库存） | ⏳ |
| Phase 5 | 两级缓存、商家侧、工程化与压测 | ⏳ |

## 文档

- [PLAN.md](PLAN.md) — 改造总纲、阶段验收标准
- [docs/architecture.md](docs/architecture.md) — 架构与链路
- [docs/data-design.md](docs/data-design.md) — 数据与消息契约
- [docs/upgrade-manifest.md](docs/upgrade-manifest.md) — 升级清单
- [docs/env-check.md](docs/env-check.md) — 环境核查
- [docs/phase-0-notes.md](docs/phase-0-notes.md) — Phase 0 修复记录
