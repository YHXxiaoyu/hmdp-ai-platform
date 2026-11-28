# 数据设计

> 原则：**业务数据归 MySQL（Java 独占），AI 数据归 PostgreSQL（Python 独占），向量归 Milvus（Python 独占）。**

---

## 1. 数据归属

| 数据 | 存储 | Owner | 访问方 |
|---|---|---|---|
| shop / voucher / order / blog / user | MySQL `hmdp` | Java | Java 写；Python 走内部 API 读 |
| ai_task（生成任务状态） | MySQL `hmdp` | Java | Java 写；Python 只回传结果 |
| merchant / appointment | MySQL `hmdp` | Java | Java |
| ai_skill（技能配置） | PostgreSQL `hmdp_ai` | Python | Python |
| ai_call_log（调用日志） | PostgreSQL `hmdp_ai` | Python | Python |
| LangGraph checkpoint | PostgreSQL `hmdp_ai` | Python | Python（自动建表） |
| 文档向量 | Milvus `hmdp` | Python | Python |
| 缓存/库存/ZSet | Redis | Java | Java 写；Python 读可选 |

---

## 2. MySQL 新增表

### 2.1 `ai_task`（AI 生成任务）

```sql
CREATE TABLE `ai_task` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`      BIGINT UNSIGNED NOT NULL COMMENT '发起用户',
  `skill_code`   VARCHAR(64)  NOT NULL COMMENT '技能编码',
  `biz_type`     VARCHAR(32)  NULL COMMENT 'blog / review / voucher',
  `biz_id`       BIGINT UNSIGNED NULL COMMENT '关联业务 id',
  `status`       TINYINT NOT NULL DEFAULT 0 COMMENT '0待处理 1处理中 2成功 3失败',
  `request_json` JSON NULL COMMENT '入参快照',
  `result_text`  MEDIUMTEXT NULL COMMENT '生成结果',
  `error_msg`    VARCHAR(512) NULL,
  `created_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `created_at`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 2.2 `merchant`（商家）

```sql
CREATE TABLE `merchant` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `name`          VARCHAR(128) NOT NULL,
  `phone`         VARCHAR(16)  NOT NULL,
  `password_hash` VARCHAR(128) NOT NULL,
  `shop_id`       BIGINT UNSIGNED NULL,
  `status`        TINYINT NOT NULL DEFAULT 1,
  `created_at`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 2.3 `appointment`（预约）

```sql
CREATE TABLE `appointment` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `shop_id`     BIGINT UNSIGNED NOT NULL,
  `user_id`     BIGINT UNSIGNED NOT NULL,
  `slot_date`   DATE NOT NULL,
  `slot_time`   TIME NOT NULL,
  `status`      TINYINT NOT NULL DEFAULT 0 COMMENT '0待确认 1已确认 2已到店 3已取消',
  `remark`      VARCHAR(255) NULL,
  `created_at`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_shop_user_slot` (`shop_id`, `user_id`, `slot_date`, `slot_time`),
  KEY `idx_shop_date` (`shop_id`, `slot_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 2.4 幂等索引（秒杀）

```sql
-- 防止同一用户对同一券重复下单（DB 兜底，MQ 至少一次投递）
ALTER TABLE `tb_voucher_order`
  ADD UNIQUE KEY `uk_user_voucher` (`user_id`, `voucher_id`);
```

> 上线前先查重，避免历史数据冲突。

---

## 3. PostgreSQL `hmdp_ai`

```sql
CREATE DATABASE hmdp_ai;
CREATE ROLE hmdp_ai LOGIN PASSWORD '<strong-password>';
GRANT ALL PRIVILEGES ON DATABASE hmdp_ai TO hmdp_ai;

\c hmdp_ai
CREATE EXTENSION IF NOT EXISTS pgcrypto;
```

### 3.1 `ai_skill`

```sql
CREATE TABLE ai_skill (
  code            VARCHAR(64)  PRIMARY KEY,
  name            VARCHAR(128) NOT NULL,
  description     TEXT,
  system_prompt   TEXT         NOT NULL,
  user_template   TEXT         NOT NULL,
  output_schema   JSONB,
  model           VARCHAR(64)  NOT NULL DEFAULT 'deepseek-v4-flash',
  temperature     NUMERIC(3,2) NOT NULL DEFAULT 0.70,
  max_tokens      INT          NOT NULL DEFAULT 1024,
  version         INT          NOT NULL DEFAULT 1,
  enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
  created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
```

### 3.2 `ai_call_log`

```sql
CREATE TABLE ai_call_log (
  id                BIGSERIAL PRIMARY KEY,
  message_id        VARCHAR(64) UNIQUE NOT NULL,
  skill_code        VARCHAR(64),
  user_id           BIGINT,
  session_id        VARCHAR(128),
  status            VARCHAR(16) NOT NULL,
  tokens_prompt     INT,
  tokens_completion INT,
  latency_ms        INT,
  cost              NUMERIC(10,6),
  error             TEXT,
  trace_id          VARCHAR(64),
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_call_log_skill_time ON ai_call_log (skill_code, created_at DESC);
CREATE INDEX idx_call_log_user_time  ON ai_call_log (user_id, created_at DESC);
```

### 3.3 LangGraph checkpoint

`langgraph-checkpoint-postgres` 启动时调用 `PostgresSaver.setup()` 自动创建：
`checkpoints`、`checkpoint_blobs`、`checkpoint_writes`。
**不要手写这三张表**，交给库管理。

---

## 4. Milvus

- database：`hmdp`
- collection：`hmdp_doc`
- 维度：1024（DashScope `text-embedding-v3`）
- 索引：HNSW + COSINE（`M=16, efConstruction=200`），检索 `ef=64`

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | INT64 (pk, auto) | 主键 |
| `shop_id` | INT64 | 标量过滤 |
| `doc_type` | VARCHAR(32) | shop_desc / blog / review |
| `content` | VARCHAR(4096) | 原文 |
| `embedding` | FLOAT_VECTOR(1024) | 向量 |
| `created_at` | INT64 | 增量同步 |

> Milvus 只做检索，不存会话。会话正文在 PG。

---

## 5. RabbitMQ 拓扑

- vhost：`/hmdp`
- 用户：`hmdp` / `<password>`

| Exchange | 类型 | Queue | 路由键 | 生产者 | 消费者 |
|---|---|---|---|---|---|
| `ai.skill.exchange` | topic | `ai.skill.queue` | `ai.skill.*` | Java | Python |
| `ai.result.exchange` | topic | `ai.result.queue` | `ai.result.*` | Python | Java |
| `order.exchange` | direct | `order.create.queue` | `order.create` | Java | Java |
| `order.delay.exchange` | direct | `order.delay.queue` | `order.delay` | Java | Java |
| `ai.dlx` | direct | `ai.dlx.queue` | `ai.dead` | — | 监控 |
| `order.dlx` | direct | `order.dlx.queue` | `order.dead` | — | 监控 |

- 所有队列 `durable=true`，消息 `PERSISTENT`
- `order.delay.queue` 设 `x-message-ttl=900000`（15 min）+ `x-dead-letter-exchange=order.exchange` + `x-dead-letter-routing-key=order.create`
- 消费者 `prefetch_count=1`，手动 ack
- 幂等：消息头 `messageId` + `ai_call_log.message_id` / `uk_user_voucher`

### 消息体示例

```json
// ai.skill.queue
{
  "messageId": "uuid",
  "taskId": 1001,
  "skillCode": "blog_generate",
  "userId": 2,
  "params": { "shopId": 10, "keywords": ["约会", "安静"] },
  "traceId": "abc"
}
```

```json
// ai.result.queue
{
  "messageId": "uuid",
  "taskId": 1001,
  "status": "success",
  "content": "...",
  "tokens": { "prompt": 320, "completion": 180 },
  "latencyMs": 4200
}
```

---

## 6. 一致性约定

- 不做跨服务分布式事务，采用**最终一致**
- Java 写业务后发 MQ；Python 只读业务，异步结果回传
- 秒杀：Redis 预扣 → MQ → DB；失败进 DLX + 对账 Job
- 缓存：先更新 DB，再删缓存；本地缓存用 Redis pub/sub 广播失效
