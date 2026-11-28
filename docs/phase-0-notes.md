# Phase 0 修复记录

> 范围：升级后暴露的编译问题 + 原项目已知缺陷。
> 验证方式：`mvn clean compile` + `mvn spring-boot:run` + 接口实测。

---

## 1. 秒杀消费端 proxy 竞态

### 原问题

```java
// Web 请求线程里赋值
proxy = (IVoucherOrderService) AopContext.currentProxy();

// 消费线程里读取
proxy.createVoucherOrder(voucherOrder);
```

- `proxy` 是普通字段，Web 线程写、消费线程读，存在可见性/竞态
- 服务启动后如果没人下过单，`proxy` 为 null，消费线程直接 NPE
- `AopContext` 依赖线程上下文，跨线程不可靠

### 修复

```java
@Lazy
@Autowired
private IVoucherOrderService self;

// 消费线程中
self.createVoucherOrder(voucherOrder);
```

- `@Lazy` 注入自己，拿到的是 Spring 代理，`@Transactional` 正常生效
- 不再依赖 `AopContext`，也不存在跨线程赋值
- 消费线程改为 `ApplicationReadyEvent` 之后启动，确保容器、事务代理、数据库连接都已就绪
- 消费组不存在时用 `XGROUP CREATE ... MKSTREAM` 自动创建
- 处理成功才 `ack`；失败留在 pending-list，500ms 后重试

---

## 2. 缓存逻辑过期写错

### 原问题

`CacheClient.queryWithLogicalExpire` 重建时调用的是 `this.set(...)`（写普通 TTL），
而读的时候按 `RedisData` 结构解析，导致重建后数据结构错乱；同时重建是**同步**的，
请求会被数据库查询阻塞。

### 修复

- 重建改用 `setWithLogicalExpire(...)`
- 重建放到独立线程池（有界队列 + CallerRuns 兜底）
- 锁改为 token 校验 + 30 秒过期，异步任务在 `finally` 里释放锁
- 数据被删除时直接删缓存，不再返回旧值

### 顺带修复

`queryWithPassThrough` 的空值缓存原来写死 `CACHE_SHOP_KEY + id`，
现在改成当前 `key`，避免泛型方法用于其他业务时写错前缀。

---

## 3. 热门 / 关注流 N+1

### 原问题

```java
records.forEach(blog -> {
    queryBlogUser(blog);   // 每条博客一次 getById
    isBlogLiked(blog);     // 每条博客一次 ZSCORE
});
```

10 条博客 = 10 次数据库查询 + 10 次 Redis 往返。

### 修复

- `fillBlogUsers`：收集 userId 后一次 `listByIds`
- `fillBlogLiked`：`executePipelined` 批量发 `ZSCORE`

---

## 4. logout

原来直接返回 `Result.fail("功能未完成")`。

修复：

- `POST /user/logout` 读取 `Authorization` 头
- `UserServiceImpl.logout` 删除 `login:token:{token}`
- 注意：该接口未在登录拦截器放行名单里，未登录请求会先被 401 拦截，这是预期行为

---

## 5. 上传目录与安全

- `SystemConstants.IMAGE_UPLOAD_DIR` 硬编码删除，改 `@Value("${IMAGE_UPLOAD_DIR:...}")`
- 上传限制后缀：`jpg/jpeg/png/gif/webp`
- 删除接口增加 canonical path 校验，阻止 `../../` 路径穿越
- 上传根目录不存在时自动创建

---

## 验证结果

| 项 | 结果 |
|---|---|
| `mvn clean compile` | BUILD SUCCESS |
| `mvn spring-boot:run` | `Started HmDianPingApplication` |
| 秒杀消费者 | `秒杀订单消费者已启动` |
| Redis 消费组 | `stream.orders` / `g1`，1 consumer，pending 0 |
| `/actuator/health` | `{"status":"UP"}` |
| `/blog/hot` | 正常，作者 name/icon 已补齐 |
| `/upload/blog/delete?name=../../etc/passwd` | `错误的文件名称` |

---

## 踩坑记录

| 报错 | 原因 | 解决 |
|---|---|---|
| `createGroup(..., boolean)` 找不到方法 | 当前 Spring Data Redis 无四参重载 | 用 `RedisCallback` + `xGroupCreate(..., mkStream=true)` |
| `InterruptedException` 不允许被捕获 | 主循环 try 体内没有声明抛出该检查异常 | 去掉多余的 catch，中断交给 while 条件判断 |
| `Base64Utils` 找不到 | Spring 6 删除 | 删除未使用 import |
| `Long` 不能转 `int` / `Integer` | MyBatis-Plus 3.5 `count()` 返回 `Long` | 接收类型改为 `Long` / `long` |
