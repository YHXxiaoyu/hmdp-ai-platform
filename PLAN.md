# 拾味 · 改造总纲

> 状态：Phase 0 / 1 / 2 / 3 / 4 / 5 / 6 完成（2026-12-03）
> 仓库：https://github.com/YHXxiaoyu/shiwei-ai-platform
> 约定：设计与文档由 Claude 维护；**代码由 Claude 写、用户粘贴验证**；每阶段结束统一验收，不逐行写测试。
> 关联文档：[架构与链路](docs/architecture.md) · [升级清单](docs/upgrade-manifest.md) · [数据设计](docs/data-design.md) · [环境核查](docs/env-check.md)

---

## 1. 定位

**拾味** 的产品定位是 **AI 智能经营中台**：

- **Java 侧**：业务事务、网关、MQ 生产与订单消费
- **Python 侧**：AI 技能编排、Agent、RAG、MCP
- **对外只暴露 Java**；Python 不直连业务库

---

## 2. 目标与不做

### 目标

1. 原版业务跑通，并修掉已知缺陷
2. 升级到与「安心保」一致的 Java 21 + Spring Boot 3.5.16
3. 双栈：Java 管业务，Python 管 AI
4. 四条可演示链路：AI 写探店笔记、智能客服、MCP 工具调用、秒杀异步下单
5. 有量化：吞吐、延迟、缓存命中率、AI 成功率

### 不做（防止跑偏）

- ❌ 微服务 / Spring Cloud（先模块化）
- ❌ Kafka（RabbitMQ 够用且已会）
- ❌ Celery（aio-pika 直连更可控）
- ❌ pgvector（已有 Milvus）
- ❌ Python 直连 MySQL
- ❌ 一开始就上 Spring Security（沿用现有拦截器，后续可选）

---

## 3. 技术栈定稿（对齐安心保）

| 层 | 选型 |
|---|---|
| JDK | **21** |
| Spring Boot | **3.5.16** |
| MyBatis-Plus | 3.5.9（`spring-boot3-starter` + `jsqlparser`） |
| 接口文档 | knife4j-openapi3-ui 4.5.0 + springdoc 2.8.17 |
| 缓存 | Redis + Caffeine（两级） |
| 业务库 | MySQL 8 |
| MQ | **RabbitMQ**（Spring AMQP + aio-pika） |
| AI 服务 | Python **3.14** + FastAPI + Pydantic v2 + uv |
| Agent | LangGraph + `langgraph-checkpoint-postgres` |
| 向量 | **Milvus v3.0.0**（独立 database `hmdp`） |
| AI 关系存储 | PostgreSQL 16（独立库 `hmdp_ai`） |
| Embedding | DashScope `text-embedding-v3`（1024 维） |
| LLM | DeepSeek / DashScope 可切换 |
| 内部调用 | `X-Internal-Token` + WebClient |
| 部署 | Docker 多阶段 + docker-compose |

---

## 4. 阶段计划

### Phase 0 · 升级与清底（第 1 周）

**0.1 环境与仓库**
- [x] `git init` + 基线提交 + 推送 GitHub（`shiwei-ai-platform`）
- [ ] IDEA 项目 SDK 设为 JDK 21；Maven Runner JRE 设为 21
- [x] `uv python install 3.14`（已装 3.14.8）
- [x] VM `hm-mysql` 建库 `hmdp` 并导入 11 张表

**0.2 技术栈升级**（详见 [upgrade-manifest.md](docs/upgrade-manifest.md)）
- [x] `pom.xml` → Boot 3.5.16 + Java 21，依赖替换
- [x] 全局 `javax.*` → `jakarta.*`（29 处）
- [x] 删除 `com.sun.xml.internal.*` 与 `Base64Utils` 等失效 import
- [x] `application.yaml` 配置项迁移
- [x] 编译通过，启动成功：`/actuator/health` UP，`/shop/1`、`/shop-type/list` 正常

**0.3 修已知 Bug**
- [x] `VoucherOrderServiceImpl` proxy 跨线程竞态
- [x] `CacheClient.queryWithLogicalExpire` 用错 set 方法、同步重建
- [x] `queryWithPassThrough` 空值 key 写死
- [x] 热门/关注流 N+1 批量查询
- [x] 补 `logout`

**0.4 配置外置**
- [x] `.env` + `.env.example`，敏感项无默认值
- [x] profiles：`local` / `prod`
- [x] 日志加入 `traceId`
- [x] 硬编码上传路径外置

**验收**：项目能编译、能启动；登录/店铺/秒杀原链路全通；仓库无明文密码。

---

### Phase 1 · 双栈地基（第 2 周）

- [x] VM 新增 RabbitMQ 容器（vhost `/hmdp`，放行 5672）
- [x] PG 建 `hmdp_ai` 库 + 角色 + 表
- [x] Milvus 建 database `hmdp` + collection `hmdp_doc`
- [x] Java：`/internal/v1/**` + `InternalTokenInterceptor`
- [x] Java：Spring AMQP（confirm / 手动 ack / DLX）
- [x] Python：FastAPI 骨架、`/health`、`aio-pika` 消费者、`MilvusClient` 封装
- [x] `.env.example` 双端对齐
- [x] 工程结构：根目录三层合一（Git / Maven / IDEA）；包结构对齐 hmall（`common` / `domain` / `interceptor`）

**验收**：Java 调 Python `/health`；Python 调 Java `/internal/v1/shop/1`；MQ 收发一条消息；Milvus 增删查一条向量。

---

### Phase 2 · AI 技能中心（第 3 周）

- [x] `ai_skill` 表 + 技能执行器 + 模型客户端（OpenAI 兼容，DashScope/DeepSeek 可切换）
- [x] 技能 `blog_summary`（同步）+ `blog_generate`（异步）
- [x] 输出 JSON Schema 校验 + 重试 + 失败降级模板
- [x] `ai_call_log` 记录 token / 延迟 / 状态
- [x] MySQL `ai_task` 任务表 + 状态机（0待处理 / 1处理中 / 2成功 / 3失败）
- [x] Java 入口：`/ai/summary/{blogId}`（同步）、`/ai/blog-generate`（异步）、`/ai/task/{id}`

**验收**：输入一条笔记生成摘要与探店文案；日志有 token 与耗时；非法输出能降级。

---

### Phase 3 · RAG + 智能客服 + MCP（第 4 周）

- [x] 店铺/笔记 → 切分 → embedding → Milvus 入库（批量嵌入，359 分块 19 秒）
- [x] 检索接口 + 32 题评测集（店铺召回@5 0.969，MRR 0.917）
- [x] LangGraph 会话（PG checkpointer）+ 工具调用
- [x] FastMCP 封装 4 个业务工具，与 Agent 共用 `business` 层
- [x] Java SSE 透传 `/ai/chat` + threadId 隔离 + traceId 全链路

**验收**：Claude Desktop 里问「这家店有什么券」能自行调工具；客服 3 轮上下文不丢。

---

### Phase 4 · 秒杀迁 RabbitMQ（第 5 周）

- [x] Redis Stream → RabbitMQ（Lua 预扣 + 发件箱原子写入，relay 负责投递）
- [x] 订单状态机（未支付 / 已支付 / 已取消）
- [x] 延迟队列超时回补（TTL 可配）+ 对账 Job 兜底
- [x] `messageId` + DB 唯一索引幂等
- [x] 订单 MQ 链路 traceId（消息头传递，监听器接回 MDC）

**验收**：200 并发抢 126 库存零超卖；2 分钟 TTL 实测超时取消并回补；服务停机期间下单重启后自动落库。
（AI 链路的 MQ traceId 尚未传，留到 Phase 5）

---

### Phase 5 · 缓存 + 商家侧 + 工程化（第 6 周）

- [x] 两级缓存（Caffeine + Redis）+ 布隆 + 随机 TTL
- [x] 商家侧（店铺/券/评价回复）+ 预约模块
- [x] Knife4j、Actuator、统一异常/校验
- [x] docker-compose 编排 + CI + 压测报告 + README 架构图
- [x] 顺带补：AI 链路 MQ traceId、测试数据清理脚本

**验收**：店铺详情 325 QPS / 列表 77 QPS，P99 476 / 1081 ms；
秒杀 200 并发零超卖；评论、预约、回复、看板全链路通过。

---

### Phase 6 · 交易闭环（2026-12-03）

- [x] 站内信：`tb_notice`，评价回复 / 预约 / 订单事件同事务写入，未读数与已读
- [x] 支付回调：`tb_payment`、HMAC-SHA256 验签、金额核对、幂等、超时关闭
- [x] 订单核销：已支付 → 已核销，条件更新防重复，商家订单列表
- [x] 退款：2→5→6 / 5→2，DB + Redis 库存回补，支付单联动
- [x] 登录：密码登录（BCrypt）、注册、修改密码；验证码一次性使用
- [x] 商家经营台：Vue 3 + TypeScript + Vite + Element Plus，覆盖看板 / AI 分析 / 订单 / 券 / 预约 / 评价 / 店铺
- [x] 用户端 H5 重构：原 Vue 2 静态页升级为 Vue 3 + TS，补支付 / 订单 / 退款 / 消息中心 / AI 客服 / AI 摘要 / AI 生成
- [x] 商家数据分析：营业额 / 订单 / 客单价 / 核销 / 退款指标，ECharts 趋势图，热销券 Top5
- [x] 商家 AI 回复评价：生成草稿 → 商家编辑 → 发布，模型不可用时模板降级
- [x] 用户端 AI 搜索：一句话解析成筛选条件（类型 / 人均 / 评分），关键词无结果自动放宽
- [x] 社交与附近：关注 / 粉丝 / 关注流 / 作者关注，附近按 Redis GEO 真实距离排序
- [x] 附近地图：腾讯位置服务 GL JS，价格气泡标记、定位蓝点、点标记弹店铺卡片
- [x] 用户端预约：店铺详情预约表单（日期 / 时段 / 人数 / 联系人）、我的预约列表与取消
- [x] 资料编辑：昵称、头像、城市、简介、性别、生日；首页与列表滚动分页

**验收**：支付 / 核销 / 退款 / 站内信 / 密码登录共 50+ 项接口验证通过；
两笔并发核销只有一笔成功；退款后库存 DB 与 Redis 一致。

---

## 5. 风险与对策

| 风险 | 对策 |
|---|---|
| 本机默认 JDK 8 / Python 3.10 | IDEA 指 JDK 21；uv 安装 3.14 |
| VM 仅 2C/3.7G | 只加 RabbitMQ；Java/Python 跑 Windows |
| VM 端口未确认 | 见 [env-check.md](docs/env-check.md)，开工前确认 |
| `javax` 漏改 | 编译报错兜底，按清单逐文件替换 |
| Knife4j 版本冲突 | 只引 UI，不引 starter |
| MyBatis-Plus 分页失效 | 必须加 `mybatis-plus-jsqlparser` |
| AI 输出不稳定 | Schema 校验 + 重试 + 模板降级 |
| token 成本失控 | 按用户限流 + 预算熔断 |
| 双写不一致 | Python 只读业务，走内部 API |

---

## 6. 简历映射

```
技术栈：Java · Spring Boot · MyBatis-Plus · MySQL · Redis · Lua · RabbitMQ
        Python · FastAPI · aio-pika · LangGraph · MCP · PostgreSQL · Milvus

- 双栈异构：Java 负责业务事务与网关，Python 负责 AI 技能编排；
  RabbitMQ 异步解耦长任务，内部 Token 控制服务间调用
- 秒杀：Redis 预扣 + Lua 原子校验 + MQ 异步落库 + 延迟队列超时回补，
  messageId 唯一索引保证幂等
- 缓存：Caffeine + Redis 两级缓存、布隆过滤器、随机 TTL
- AI 技能中心：Prompt / 输出 Schema 存库可热更新
- RAG：Milvus（HNSW + COSINE）向量检索，PG 存会话与日志
- MCP：FastMCP 封装店铺/券/订单工具，Claude Desktop 演示
```

---

## 7. 下一步

Phase 6 已验收（2026-12-03）：站内信、支付回调、订单核销、退款、
密码登录 / 注册 / 修改密码全部完成；交易闭环从下单、支付、核销到退款全线打通。

**待验证**：本地机器没有 Docker CLI，`docker compose --profile app up --build`
的镜像构建尚未实际执行，需要在有 Docker 的机器上跑一次。

已完成（2026-12-03）：

- 多实例 L1 失效：Redis 发布订阅广播，改完立即生效
- AI 经营分析：Java 汇总数据，Python `shop_analysis` 生成诊断，模型不可用时模板降级
- 上传对象存储：`FileStorage` 抽象，local / 阿里云 OSS 按配置切换
- 商家经营台：Vue 3 + TypeScript + Vite + Element Plus，覆盖看板 / 订单 / 券 / 预约 / 评价 / 店铺

已完成（2026-12-04）：

- 关键链路单测：支付验签、密码哈希、手机号校验、商家归属、看板聚合、
  AI 回复降级、AI 搜索编排，共 34 个用例（`mvn test`，不依赖中间件）
- CI 跑测试：surefire 默认排除 `integration` 标签，GitHub Actions 改为 `mvn package`（含单测）

后续计划（按优先级）：

- 部署与演示：镜像构建验证、部署到阿里云学生机、演示材料
- 业务增强：预约容量与自动完成、核销码 / 二维码、券有效期校验
- 基础设施：Flyway、Prometheus / Grafana、多实例压测
