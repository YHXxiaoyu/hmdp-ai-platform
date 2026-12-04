# 拾味 · AI 智能经营中台

**拾味** 是一个面向本地生活与商家经营的**双栈 AI 经营中台**：

- **Java** 负责业务事务、登录态、缓存、秒杀与消息生产，是唯一对外入口
- **Python** 负责 AI 技能、LangGraph Agent、RAG 与 MCP，不直连业务库
- 两者通过 **RabbitMQ** 异步解耦，通过 `/internal/v1/**` + `X-Internal-Token` 通信

---

## 架构

```mermaid
flowchart LR
    B[浏览器 / App] -->|HTTP / SSE| J

    subgraph J[Java · Spring Boot 3.5]
        direction TB
        J1[业务接口 / 登录态]
        J2[两级缓存 Caffeine + Redis]
        J3[秒杀 Lua + 发件箱]
        J4[商家侧 / 预约 / 评价]
    end

    J <-->|RabbitMQ<br/>ai.skill / ai.result / order.*| P

    subgraph P[Python · FastAPI]
        direction TB
        P1[AI 技能中心]
        P2[LangGraph 客服]
        P3[RAG 检索]
        P4[FastMCP 工具]
    end

    J --> M[(MySQL<br/>业务库)]
    J --> R[(Redis<br/>缓存 / 库存 / 锁)]
    P --> PG[(PostgreSQL<br/>会话 / 日志)]
    P --> V[(Milvus<br/>向量检索)]

    P -.->|/internal/v1<br/>X-Internal-Token| J
```

| 层 | 技术 |
|---|---|
| 业务服务 | Java 21 · Spring Boot 3.5.16 · MyBatis-Plus · Redis + Caffeine · Redisson |
| 消息 | RabbitMQ（confirm / 手动 ack / DLX / 延迟队列 / 发件箱） |
| AI 服务 | Python 3.14 · FastAPI · Pydantic v2 · uv |
| Agent / RAG / 工具 | LangGraph · langgraph-checkpoint-postgres · FastMCP · DashScope Embedding |
| 存储 | MySQL（业务）· PostgreSQL（AI）· Milvus（向量）· Redis（缓存） |
| 文档 / 运维 | Knife4j · Actuator · Docker Compose · GitHub Actions |

## 功能一览

| 模块 | 能力 |
|---|---|
| 用户端 | 登录、店铺、券、探店笔记、点赞/关注、评价 |
| 秒杀 | Lua 原子预扣 + Redis 发件箱 + RabbitMQ 异步落库、延迟队列超时回补、对账 Job |
| 缓存 | Caffeine + Redis 两级、布隆过滤器、随机 TTL、分布式锁防击穿 |
| 商家侧 | 开店 / 改资料 / 营业停业、发布普通券与秒杀券、上下架、预约管理、评价回复、经营看板 |
| 商家经营台 | Vue 3 + TypeScript 管理台：看板、数据分析（营业额趋势 / 热销榜）、AI 经营分析、订单核销、券、预约、评价、店铺设置 |
| 用户端 H5 | 首页懒加载与关注流、附近（真实坐标距离 + 腾讯地图）、店铺、预约、秒杀、支付、订单、退款、消息中心、笔记、资料编辑、AI 客服/摘要/生成 |
| 交易闭环 | 支付单 + HMAC 回调验签、订单核销、退款（2→5→6 / 5→2）、库存回补 |
| 消息中心 | 评价回复 / 预约 / 订单 / 关注事件通知，互动·交易·系统分类，未读数、已读、全部已读 |
| 社交 | 关注 / 取关 / 关注数粉丝数、关注列表、关注流、笔记作者关注 |
| 登录 | 手机验证码、密码登录（BCrypt）、注册、修改密码 |
| AI 技能 | 笔记摘要（同步）、探店文案生成（异步 MQ）、商家评价回复草稿 |
| AI 搜索 | 自然语言解析成类型 / 人均 / 评分条件，Java 查库，模型不可用降级关键词 |
| 智能客服 | LangGraph ReAct Agent + PG 会话记忆 + SSE 流式返回 |
| RAG | 店铺/笔记/评价切分入库、Milvus 向量检索、32 题评测集 |
| MCP | FastMCP 封装店铺/券/订单工具，可被外部 AI 客户端调用 |

## 目录结构

```
.
├── pom.xml                  Java 业务服务（Maven 根）
├── src/                     业务代码
├── ai-service/              Python AI 服务
├── frontend-merchant/       商家经营台（Vue 3 + TypeScript + Vite）
├── frontend-user/           用户端 H5（原点评页面重构）
├── deploy/                  Compose、建库/迁移脚本、压测脚本
├── docs/                    架构、数据设计、压测报告、阶段记录
├── .github/workflows/       CI
├── Dockerfile               Java 多阶段构建
├── .env.example             配置模板（复制为 .env）
└── PLAN.md                  改造总纲与阶段计划
```

## 界面预览

<p>
  <img src="docs/screenshots/01-home.jpg" width="220" alt="用户端首页" />
  <img src="docs/screenshots/03-nearby-map.jpg" width="220" alt="附近地图" />
  <img src="docs/screenshots/04-ai-search.jpg" width="220" alt="AI 搜索" />
  <img src="docs/screenshots/02-shop-detail.jpg" width="220" alt="店铺详情" />
</p>
<p>
  <img src="docs/screenshots/07-merchant-dashboard.jpg" width="440" alt="商家经营看板" />
  <img src="docs/screenshots/08-merchant-stats.jpg" width="440" alt="数据分析" />
</p>

完整 3 分钟演示路线见 [docs/demo.md](docs/demo.md)。

## 快速开始

### 方式一：本地开发（推荐调试用）

前置：JDK 21、Maven 3.9+、uv、Docker（起中间件）。

```bash
# 1. 起中间件
cd deploy && docker compose up -d

# 2. 配置
cp .env.example .env          # 填数据库 / Redis / MQ / 模型 Key

# 3. Java（默认 8083）
mvn spring-boot:run

# 4. Python（默认 8000）
cd ai-service
cp .env.example .env
uv run uvicorn app.main:app --port 8000 \
  --loop app.core.eventloop:selector_loop_factory

# 5. 商家经营台（默认 5173）
cd frontend-merchant
npm install
npm run dev

# 6. 用户端 H5（默认 5174）
cd frontend-user
npm install
npm run dev
```

### 方式二：整栈容器（可选）

```bash
cd deploy
docker compose --profile app up -d --build
```

会额外构建并启动 `hmdp-java`（8083）和 `hmdp-python`（8000）。
不加 `--profile app` 时只启动中间件，和本地开发方式一致。

## 测试

```bash
# 纯单元测试：不需要 MySQL / Redis / RabbitMQ（CI 跑的就是这一步）
mvn test

# 集成测试：需要本机中间件，打了 integration 标签
mvn test -Dgroups=integration
```

单测覆盖支付回调验签、密码哈希、手机号校验、商家归属校验、
看板数据聚合、AI 回复降级、AI 搜索编排等关键链路。

## 常用地址

| 地址 | 说明 |
|---|---|
| `http://127.0.0.1:8083/doc.html` | Knife4j 接口文档（用户端 / AI / 内部接口三组） |
| `http://127.0.0.1:8083/actuator/health` | 健康检查（db / redis / rabbit 明细） |
| `http://127.0.0.1:8000/health` | Python 依赖状态 |
| `http://127.0.0.1:8000/docs` | FastAPI 自带文档 |
| `http://localhost:5173` | 商家经营台（体验账号 `13686869696 / 123456`） |
| `http://localhost:5174` | 用户端 H5（同一体验账号） |

内部接口调试：

```bash
# 不带 token → 401
curl http://127.0.0.1:8083/internal/v1/shop/1

# 带 token → 业务数据
curl -H "X-Internal-Token: <INTERNAL_TOKEN>" http://127.0.0.1:8083/internal/v1/shop/1
```

## 量化结果

| 指标 | 结果 |
|---|---|
| 店铺详情 QPS（L1 命中，100 并发） | 325 |
| 店铺列表 QPS（每次查 MySQL，50 并发） | 77.5 |
| 缓存带来的 QPS 提升 | 约 4.2× |
| 秒杀 200 并发抢 126 库存 | 126 成功、0 超卖、0 异常 |

完整方法、P50/P95/P99 与局限见 [docs/benchmark.md](docs/benchmark.md)。

## 阶段进度

| 阶段 | 内容 | 状态 |
|---|---|---|
| Phase 0 | 升级 Java 21 / Boot 3.5，修复原项目缺陷 | ✅ |
| Phase 1 | 双栈地基：内部接口、RabbitMQ、Python 骨架 | ✅ |
| Phase 2 | AI 技能中心（同步摘要 / 异步生成） | ✅ |
| Phase 3 | RAG + 智能客服 + MCP 工具 | ✅ |
| Phase 4 | 秒杀迁 RabbitMQ（发件箱 + 延迟队列 + 状态机） | ✅ |
| Phase 5 | 两级缓存、商家侧、工程化与压测 | ✅ |
| Phase 6 | 站内信、支付回调、订单核销、退款、密码登录/注册、商家经营台 | ✅ |

## 文档

- [PLAN.md](PLAN.md) — 改造总纲、阶段验收标准
- [docs/brand.md](docs/brand.md) — 品牌规范（可视版：[brand/index.html](brand/index.html)）
- [docs/architecture.md](docs/architecture.md) — 架构与链路
- [docs/data-design.md](docs/data-design.md) — 数据与消息契约
- [frontend-merchant/README.md](frontend-merchant/README.md) — 商家经营台
- [docs/benchmark.md](docs/benchmark.md) — 压测报告
- [docs/upgrade-manifest.md](docs/upgrade-manifest.md) — 升级清单
- [docs/env-check.md](docs/env-check.md) — 环境核查
- [deploy/README.md](deploy/README.md) — 中间件与容器编排

## 安全约定

- `.env` 已在 `.gitignore` 中，**不要提交**
- 业务写接口只走 `/merchant/**`（登录 + 店主校验）
- Python 只能通过 `X-Internal-Token` 访问 `/internal/**`，不能直连 MySQL
- 布隆过滤器、空值缓存、参数校验、统一异常共同构成输入边界
