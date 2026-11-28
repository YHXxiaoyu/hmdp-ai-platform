# 升级清单 · Java 8 / Boot 2.3 → Java 21 / Boot 3.5.16

> 对齐基准：`D:\PythonProject\hm-insurance\insurance-biz`
> 原则：**先升级跑通，再改业务 Bug**，不要混在一起。

---

## 1. pom.xml 目标

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>3.5.16</version>
</parent>
<properties>
    <java.version>21</java.version>
</properties>
```

### 依赖替换表

| 旧 | 新 | 备注 |
|---|---|---|
| `mybatis-plus-boot-starter:3.4.3` | `mybatis-plus-spring-boot3-starter:3.5.9` | Boot 3 专用 starter |
| （无） | `mybatis-plus-jsqlparser:3.5.9` | **分页必须**，否则 `PaginationInnerInterceptor` 编译失败 |
| `mysql:mysql-connector-java:5.1.47` | `com.mysql:mysql-connector-j` | 版本交给 BOM |
| `spring-data-redis:2.6.2` | 删除 | 交给 BOM |
| `lettuce-core:6.1.6.RELEASE` | 删除 | 交给 BOM |
| `org.redisson:redisson:3.21.3` | `org.redisson:redisson:3.5x`（最新 3.x） | 旧版不兼容 Boot 3 |
| `hutool-all:5.7.17` | `hutool-all:5.8.x`（最新 5.8） | JDK 21 兼容性更好 |
| `aspectjweaver` | 保留（BOM 管版本） | 可删版本号 |
| `lombok` | 保留 | 需配 `annotationProcessorPaths` |

### 新增依赖

```xml
<!-- 参数校验 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>
<!-- RabbitMQ -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-amqp</artifactId>
</dependency>
<!-- 调 Python：WebClient + Flux<ServerSentEvent> -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-webflux</artifactId>
</dependency>
<!-- 健康检查/指标 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
<!-- 文档：只引 UI，别引 starter -->
<dependency>
    <groupId>com.github.xiaoymin</groupId>
    <artifactId>knife4j-openapi3-ui</artifactId>
    <version>4.5.0</version>
</dependency>
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
    <version>2.8.17</version>
</dependency>
```

> ⚠️ 不要引 `knife4j-openapi3-jakarta-spring-boot-starter:4.5.0`：它绑定 springdoc 2.3.0，Boot 3.5 下运行时报
> `NoSuchMethodError: getGroupConfigs()`。这是安心保已验证的坑。

---

## 2. `javax.*` → `jakarta.*` 全量清单（29 处）

### 2.1 `javax.annotation.Resource`（22 处）

| 文件 | 行 |
|---|---|
| `config/MvcConfig.java` | 12 |
| `controller/BlogController.java` | 15 |
| `controller/FollowController.java` | 8 |
| `controller/ShopController.java` | 12 |
| `controller/ShopTypeController.java` | 11 |
| `controller/UserController.java` | 16 |
| `controller/VoucherController.java` | 9 |
| `controller/VoucherOrderController.java` | 11 |
| `service/impl/BlogServiceImpl.java` | 25 |
| `service/impl/FollowServiceImpl.java` | 17 |
| `service/impl/ShopServiceImpl.java` | 25 |
| `service/impl/ShopTypeServiceImpl.java` | 13 |
| `service/impl/UserServiceImpl.java` | 22 |
| `service/impl/VoucherServiceImpl.java` | 14 |
| `service/impl/VoucherOrderServiceImpl.java` | 27 |
| `utils/CacheClient.java` | 13 |
| `utils/RedisIdWorker.java` | 7 |
| `utils/SimpleRedisLock.java` | 6 |
| `test/HmDianPingApplicationTests.java` | 14 |

### 2.2 `javax.annotation.PostConstruct`（1 处）

| 文件 | 行 |
|---|---|
| `service/impl/VoucherOrderServiceImpl.java` | 26 |

### 2.3 `javax.servlet.*`（6 处）

| 文件 | 行 | 内容 |
|---|---|---|
| `controller/UserController.java` | 17 | `HttpSession` |
| `service/IUserService.java` | 8 | `HttpSession` |
| `service/impl/UserServiceImpl.java` | 23 | `HttpSession` |
| `utils/LoginInterceptor.java` | 15/16/17 | `HttpServletRequest` / `HttpServletResponse` / `HttpSession` |
| `utils/RefreshTokenInterceptor.java` | 12/13 | `HttpServletRequest` / `HttpServletResponse` |

> `HttpSession` 在业务里实际未被使用（鉴权走 Redis token），升级时可直接删掉参数，减少改造成本。

### 2.4 JDK 内部类（1 处，必须删）

| 文件 | 行 | 内容 |
|---|---|---|
| `utils/CacheClient.java` | 8 | `com.sun.xml.internal.bind.v2.model.core.ID` |

---

## 3. 配置迁移

### 3.1 `application.yaml`

| 旧 | 新 |
|---|---|
| `spring.redis.*` | `spring.data.redis.*` |
| `driver-class-name: com.mysql.jdbc.Driver` | `com.mysql.cj.jdbc.Driver` |
| `serverTimezone=UTC` | `serverTimezone=Asia/Shanghai` |
| 明文 `password` / IP | `${MYSQL_PASSWORD}` 等环境变量 |

目标结构（对齐安心保）：

```yaml
server:
  port: 8083

spring:
  profiles:
    active: ${SPRING_PROFILES_ACTIVE:local}
  config:
    import: optional:file:.env[.properties]
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://${MYSQL_HOST}:${MYSQL_PORT:3306}/hmdp?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: ${MYSQL_USER}
    password: ${MYSQL_PASSWORD}
  data:
    redis:
      host: ${REDIS_HOST}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD}
      lettuce:
        pool:
          max-active: 10
          max-idle: 10
          min-idle: 1
          time-between-eviction-runs: 10s
  jackson:
    time-zone: Asia/Shanghai
    date-format: yyyy-MM-dd HH:mm:ss
    default-property-inclusion: non_null

internal:
  token: ${INTERNAL_TOKEN}

agent:
  base-url: ${AGENT_BASE_URL:http://127.0.0.1:8000}
  connect-timeout: 5s
  response-timeout: 120s

logging:
  pattern:
    console: "%d{yyyy-MM-dd HH:mm:ss.SSS} %5p [%X{traceId:-}] %-40.40logger{39} : %msg%n"
```

### 3.2 硬编码项

| 位置 | 内容 | 处理 |
|---|---|---|
| `application.yaml` | MySQL `root / 1234567890` | 移到 `.env` |
| `application.yaml` | Redis `123321` | 移到 `.env` |
| `RedissonConfig.java` | `redis://192.168.100.128:6379` + 密码 | 改为读配置 |
| `SystemConstants.java` | `D:\nginx-hmdp\html\hmdp\imgs\` | 改为配置项 |

---

## 4. 代码层注意事项

| 项 | 说明 |
|---|---|
| `MybatisConfig` | `PaginationInnerInterceptor` 不变，但要加 `mybatis-plus-jsqlparser` 依赖 |
| `@MapperScan` | 在 `HmDianPingApplication` 上，保持 |
| `Spring Data Redis Geo` | `org.springframework.data.redis.domain.geo.GeoReference` 在 Boot 3 仍可用 |
| `RedissonConfig` | `Config().useSingleServer()` API 不变，升级版本即可 |
| `Jackson` | `default-property-inclusion` 仍有效 |
| `WebExceptionAdvice` | `@RestControllerAdvice` 不变 |
| `Hutool JSON` | `JSONUtil` / `JSONObject` 不变 |
| `VoucherMapper.xml` | 语法兼容，无需改 |
| `static/` 资源 | 无 |
| 编译插件 | Lombok 配 `annotationProcessorPaths`（参考安心保 pom） |

---

## 5. 数据库导入注意

`src/main/resources/db/hmdp.sql` 是 **MySQL 5.6 导出**，导入 MySQL 8 会有警告（不阻断）：

- `int(8)` / `bigint(20)` 的显示宽度在 8.0.19+ 已废弃 → 可忽略警告，或导入前替换：

```bash
sed -E 's/int\([0-9]+\)/int/g; s/bigint\([0-9]+\)/bigint/g' hmdp.sql > hmdp_mysql8.sql
```

- `ROW_FORMAT = Compact`、`utf8mb4_general_ci` 均兼容
- `timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP` 兼容

---

## 6. 构建与运行

本机现状：`java` / `mvn` 默认都是 JDK 8，Boot 3 必须用 JDK 21 构建。

两种方式任选：

1. **IDEA（推荐）**
   - Project SDK → JDK 21（`C:\Users\小鱼\.jdks\ms-21.0.12.1`）
   - Settings → Build Tools → Maven → Runner → JRE → 21
2. **命令行**
   ```bash
   export JAVA_HOME="/c/Users/小鱼/.jdks/ms-21.0.12.1"
   export PATH="$JAVA_HOME/bin:$PATH"
   mvn -v   # 确认 runtime 是 21
   mvn clean package -DskipTests
   ```

---

## 7. 升级验收清单

- [ ] `mvn clean package` 成功，无编译错误
- [ ] 应用启动，无 `NoSuchMethodError` / `ClassNotFound`
- [ ] 登录（验证码 + token）正常
- [ ] 店铺详情、类型、Geo 查询正常
- [ ] 博客发布/点赞/关注流正常
- [ ] 秒杀下单正常
- [ ] `/doc.html` 可打开
- [ ] 日志出现 `traceId` 占位
- [ ] 仓库内无明文密码

---

## 8. 升级中实际修复的编译问题

| 报错 | 位置 | 修复 |
|---|---|---|
| `Base64Utils` 找不到 | `LoginInterceptor` | Spring 6 已删除该类，且未使用，删除 import |
| `Long` 不能转 `Integer` | `FollowServiceImpl:73` | `Integer count` → `Long count` |
| `Long` 不能转 `int` | `VoucherOrderServiceImpl:273` | `int count` → `long count` |

> 原因：MyBatis-Plus 3.5.x 的 `count()` 返回值由 `int` 改为 `Long`。
