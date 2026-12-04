# 拾味 · 演示说明

面向面试演示的 3 分钟路线。截图见 [screenshots](screenshots/)。

## 一句话介绍

拾味是一个把本地生活点评业务重构为 **AI 智能经营中台** 的双栈项目：
Java 负责交易、缓存、秒杀与网关，Python 负责 AI 技能、Agent、RAG 与 MCP，
对外只暴露 Java，Python 不直连业务库。

## 启动

```bash
# 1. 中间件（MySQL / Redis / RabbitMQ / PostgreSQL / Milvus）
cd deploy && docker compose up -d

# 2. Java 业务（8083）
mvn spring-boot:run

# 3. Python AI（8000）
cd ai-service && uv run uvicorn app.main:app --port 8000 \
  --loop app.core.eventloop:selector_loop_factory

# 4. 商家经营台（5173） / 用户端 H5（5174）
cd frontend-merchant && npm run dev
cd frontend-user && npm run dev
```

体验账号：`13686869696 / 123456`（同时是商家和普通用户）。

## 3 分钟演示路线

| 时间 | 页面 | 操作 | 讲解点 |
|---|---|---|---|
| 0:00–0:25 | 首页 `/` | 城市、搜索、金刚区、瀑布流 | 移动端 480px、懒加载、关注流 |
| 0:25–0:50 | 附近 `/shops` → 地图 | 点「地图」，点价格气泡 | Redis GEO 距离排序、腾讯地图标记、WGS84→GCJ-02 |
| 0:50–1:15 | 店铺详情 `/shop/1` | 看券、点「预约」填单 | 秒杀券、预约落库、站内信通知 |
| 1:15–1:35 | AI 搜索 `/search` | 输入「附近适合请客的火锅」 | 模型只解析意图，查库在 Java；无结果自动放宽 |
| 1:35–2:05 | AI 客服 | 问「这家店有什么券」 | LangGraph Agent + 工具调用 + SSE，PG 会话记忆 |
| 2:05–2:40 | 商家看板 `/dashboard` | 看 AI 经营建议 | Java 汇总数据 → Python 生成诊断，失败降级 |
| 2:40–3:00 | 数据分析 `/stats` | 切 7/30 天 | 营业额、订单、客单价、核销、退款、热销券 |

## 面试讲解要点

1. **双栈边界**：前端只认 Java；Python 通过 `/internal/v1/**` + `X-Internal-Token` 回查业务，
   不直连 MySQL，避免双写不一致。
2. **秒杀**：Redis Lua 原子预扣 → 发件箱 → RabbitMQ 异步落库 → 延迟队列超时回补，
   `messageId` 唯一索引保证幂等；200 并发零超卖。
3. **缓存**：Caffeine + Redis 两级、布隆过滤器、随机 TTL、分布式锁防击穿，
   Redis 发布订阅广播多实例 L1 失效。
4. **AI 工程化**：技能 Prompt / Schema / 模型参数存 PostgreSQL 热更新；
   输出做 Schema 校验 + 重试 + 模板降级；调用日志记录 token 与延迟。
5. **交易闭环**：支付回调 HMAC 验签、金额核对、条件更新幂等；
   退款状态机 2→5→6 / 5→2，DB 与 Redis 库存同时回补。
6. **质量**：关键链路 34 个单元测试（支付验签、密码、归属校验、看板聚合、AI 降级、搜索编排），
   CI 执行 `mvn package`。

## 常见问题

- **附近空白 / 地图没店**：演示数据只在杭州拱墅区，人在外地点「定位到杭州」；
- **AI 没响应**：Python 服务未启动，此时接口会走模板降级；
- **本地图片不显示**：nginx（8084）未启动，上传图片走 `/imgs` 代理；
- **地图不显示**：`frontend-user/.env.local` 缺少 `VITE_TMAP_KEY`，且 Key 需授权 `localhost`。

## 截图

| 文件 | 说明 |
|---|---|
| `01-home.jpg` | 用户端首页 |
| `02-shop-detail.jpg` | 店铺详情与代金券 |
| `03-nearby-map.jpg` | 附近地图与价格标记 |
| `04-ai-search.jpg` | AI 自然语言搜索 |
| `05-bookings.jpg` | 我的预约 |
| `06-city.jpg` | 城市选择 |
| `07-merchant-dashboard.jpg` | 商家经营看板（AI 建议） |
| `08-merchant-stats.jpg` | 数据分析 |
| `09-merchant-reviews.jpg` | 评价回复 |
