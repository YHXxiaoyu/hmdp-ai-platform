# 架构与链路设计

---

## 1. 总体架构

```
                          ┌──────────────────────────────────────────────┐
 浏览器 ──► Nginx ──►     │ Java :8083（唯一公网入口）                    │
                          │  ├─ 业务：登录/店铺/券/秒杀/Feed/商家/预约     │
                          │  ├─ /internal/v1/**  ← 内部 Token，给 Python   │
                          │  ├─ WebSocket 推 AI/订单结果                   │
                          │  └─ Spring AMQP 生产/消费                      │
                          └───────────────┬──────────────────────────────┘
                                          │
        ┌─────────────────────────────────┼────────────────────────────────┐
        ▼                                 ▼                                ▼
   MySQL hmdp                      RabbitMQ (vhost /hmdp)              Redis
   （业务，Java 独占）              ai.* / order.* / *.dlx             缓存/库存/ZSet
                                          │
                          ┌───────────────┴───────────────┐
                          ▼                               ▼
                  Python :8000（FastAPI）            Java 消费者
                  ├─ AI 技能中心 / Agent              order 队列落库
                  ├─ 工具调用 → Java /internal
                  ├─ RAG 检索
                  └─ MCP Server
                          │
             ┌────────────┴────────────┐
             ▼                         ▼
    PostgreSQL hmdp_ai           Milvus（db=hmdp）
    技能配置/调用日志/            hmdp_doc 向量检索
    LangGraph checkpoint
```

---

## 2. 服务边界（硬规则）

| 能力 | 归属 | 规则 |
|---|---|---|
| 登录/店铺/券/秒杀/Feed/点赞 | Java | 强事务 + 高并发 |
| 商家侧/预约/评价运营 | Java | CRUD + 权限 |
| 技能配置、Prompt、模型调用 | Python | 迭代快、热更新 |
| Agent 编排、RAG、MCP | Python | 生态在 Python |
| **业务数据读取** | **Java 内部 API** | **Python 绝不直连 MySQL** |
| **订单落库** | **Java** | Python 不碰订单表 |

**一句话：Python 只消费 AI 队列；订单队列只由 Java 消费。**

---

## 3. 内部接口契约

统一前缀 `/internal/v1`，请求头 `X-Internal-Token: <token>`，仅内网可访问。

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/internal/v1/shop/{id}` | 店铺详情 |
| GET | `/internal/v1/vouchers/of-shop/{shopId}` | 店铺优惠券 |
| GET | `/internal/v1/orders/{id}` | 订单详情 |
| POST | `/internal/v1/agent/chat` | SSE 对话（透传 Python） |
| GET | `/internal/v1/agent/threads/{id}/messages` | 会话历史 |
| POST | `/internal/v1/ai/callback` | Python 回写任务结果（可选） |

响应统一 `R<T>`：`{ code, msg, data }`（对齐安心保）。

### Python → Java 工具调用示例

```http
GET /internal/v1/shop/123
X-Internal-Token: <token>

→ 200
{ "code": 1, "msg": "success", "data": { "id": 123, "name": "..." } }
```

### Java → Python 技能调用示例

```http
POST /ai/skill/execute
Authorization: Bearer <internal-token>
{
  "skillCode": "blog_summary",
  "params": { "blogId": 123, "content": "..." },
  "traceId": "abc"
}

→ 200
{
  "content": "...",
  "tokens": { "prompt": 320, "completion": 180 },
  "latencyMs": 1420,
  "status": "success"
}
```

---

## 4. 四条核心链路

### 链路 1 · AI 生成探店笔记（异步）

```
Java POST /blog/ai/generate
  → 写 MySQL ai_task（status=0）
  → 发 ai.skill.exchange / ai.skill.queue
Python 消费
  → 查 ai_skill 配置
  → 调 LLM（必要时调 Java 工具）
  → 写 PG ai_call_log
  → 发 ai.result.exchange / ai.result.queue
Java 消费
  → 更新 ai_task（status=2）
  → WebSocket 通知前端
  → 用户确认后落 tb_blog 草稿
```

### 链路 2 · 智能客服（同步 SSE）

```
前端 → Java /ai/chat（SSE 透传）
     → Python /internal/v1/agent/chat
Python：LangGraph 取 PG checkpoint → 向量召回 Milvus → 工具调用 Java → LLM 流式返回
```

### 链路 3 · MCP 工具调用（演示）

```
Claude Desktop ──MCP(stdio / Streamable HTTP)──► Python FastMCP
  tools: query_shop / query_voucher / query_order / call_ai_skill
  └─► Java /internal/v1/**（内网 Token）
```

### 链路 4 · 秒杀（异步 + 回补）

```
Lua（库存 + 限购）→ 发 order.exchange / order.create.queue
Java 消费
  → Redisson 锁 + DB 唯一索引幂等
  → DB 扣库存 + 落单
  → 发 order.delay.queue（15 min）
超时未支付 → DLX → 回补 Redis + DB 库存
```

---

## 5. Redis Key 规划

| Key | 类型 | 用途 | 状态 |
|---|---|---|---|
| `login:code:{phone}` | String | 验证码 | 现有 |
| `login:token:{token}` | Hash | 登录态 | 现有 |
| `cache:shop:{id}` | String | 店铺缓存 | 现有（加本地缓存） |
| `cache:shop:bloom` | Bloom | 防穿透 | 新增 |
| `lock:shop:{id}` | String | 缓存重建锁 | 现有 |
| `seckill:stock:{voucherId}` | String | 秒杀库存 | 现有 |
| `seckill:order:{voucherId}` | Set | 限购 | 现有 |
| `blog:liked:{blogId}` | ZSet | 点赞排行 | 现有 |
| `feed:{userId}` | ZSet | 关注流 | 现有 |
| `shop:geo:{typeId}` | Geo | 附近店铺 | 现有 |
| `sign:{userId}{yyyyMM}` | Bitmap | 签到 | 现有 |
| `shop:type` | String | 店铺类型 | 现有 |
| `ai:task:{id}` | String | 任务进度（可选） | 新增 |
| `lock:ai:{skill}:{userId}` | String | 技能限流/防重 | 新增 |

---

## 6. 失败与降级

| 场景 | 策略 |
|---|---|
| Python 超时 | Java 侧 3s 超时，返回模板文案 |
| Python 不可用 | Resilience4j 熔断，AI 功能降级，不影响业务 |
| LLM 输出不合 Schema | 重试 1 次 → 降级模板 |
| MQ 消费失败 | 本地重试 → `nack(requeue=false)` → DLX |
| 秒杀落库失败 | 记录补偿任务 + 定时对账 |
| Milvus 不可用 | 客服退化为关键词检索（或提示稍后） |

---

## 7. 部署拓扑

| 组件 | 位置 | 说明 |
|---|---|---|
| MySQL 8 | 本机 / VM 容器 | 业务库 `hmdp` |
| Redis | VM `192.168.100.128:6379` | 现有 |
| PostgreSQL 16 | VM `5432` | 新库 `hmdp_ai`，复用实例 |
| Milvus | VM `19530` | 新 database `hmdp`，复用实例 |
| RabbitMQ | VM 新容器 `5672` | vhost `/hmdp` |
| Java | Windows 本机 `8083` | 开发期 |
| Python | Windows 本机 `8000` | 开发期 |
| Nginx | 本机 / VM | 前端静态资源 + 反代 |

> VM 只有 2C/3.7G，应用跑 Windows 本机，避免内存争抢。
