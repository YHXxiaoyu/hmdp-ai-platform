# deploy · 中间件

一套 Docker Compose，把项目依赖的中间件全部拉起来：

| 服务 | 容器 | 端口 | 用途 |
|---|---|---|---|
| MySQL 8 | `hmdp-mysql` | 3306 | 业务库 `hmdp`（11 张表，首次启动自动导入） |
| Redis 7 | `hmdp-redis` | 6379 | 缓存 / 库存 / 分布式锁 |
| PostgreSQL 16 | `hmdp-postgres` | 5432 | AI 库 `hmdp_ai`（技能配置、调用日志） |
| RabbitMQ 3.13 | `hmdp-rabbitmq` | 5672 / 15672 | 异步消息（vhost `/hmdp`） |
| Milvus v3.0 | `hmdp-milvus` | 19530 / 9091 | 向量检索（依赖 etcd + MinIO） |

## 启动

```bash
cd deploy
docker compose up -d
```

首次启动会自动执行：

- `mysql/init/01-schema.sql` → 建 `hmdp` 库和原始 11 张表
- `mysql/init/02_ai_task.sql` → AI 任务表
- `mysql/init/03_order_mq.sql` → 秒杀订单幂等字段与索引
- `mysql/init/04_merchant.sql` → 店铺归属、预约、评价回复
- `mysql/init/05_shop_status.sql` → 店铺营业状态
- `postgres/init/01_hmdp_ai.sql` → 建 `hmdp_ai` 库、`ai_skill` / `ai_call_log`

> 已经存在的数据库不会自动重跑 init 脚本，新增的迁移需要手动执行一次。

## 连同业务服务一起启动（可选）

```bash
docker compose --profile app up -d --build
```

额外构建并启动：

| 服务 | 容器 | 端口 | 说明 |
|---|---|---|---|
| Java 业务 | `hmdp-java` | 8083 | 多阶段构建，只保留 JRE |
| Python AI | `hmdp-python` | 8000 | uv 官方镜像，依赖按 `uv.lock` 固定 |

不加 `--profile app` 时只启中间件，适合本地用 IDEA / uvicorn 调试。

## 初始化 Milvus

Milvus 容器起来后，执行一次（幂等，重复执行无害）：

```bash
bash milvus/init_collection.sh
```

会创建数据库 `hmdp`、集合 `hmdp_doc`（1024 维，HNSW + COSINE）。

## 默认账号（仅限本地开发）

| 服务 | 账号 | 密码 |
|---|---|---|
| MySQL | `hmdp` / `root` | `hmdp123` |
| Redis | — | `hmdp123` |
| PostgreSQL | `postgres`；应用用 `hmdp_ai` | `hmdp123` / `hmdp_ai123` |
| RabbitMQ | `hmdp` | `hmdp123` |

全部可以用环境变量覆盖，生产环境请务必改掉。

## 与开发机的差异

开发时这些中间件可能已经跑在共享虚拟机上（端口被其它项目占用）。
此时**不要**直接 `docker compose up`，而是只启动缺的服务，例如：

```bash
docker compose up -d rabbitmq
```

Java / Python 服务通过 `.env` 里的 host、port 指向实际地址即可。
