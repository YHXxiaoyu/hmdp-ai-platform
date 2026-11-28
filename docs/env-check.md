# 环境核查报告

> 核查时间：2026-11-28
> 核查范围：本机工具链、项目状态、配置风险、中间件连通性

---

## 1. 本机工具链

| 项 | 现状 | 结论 |
|---|---|---|
| PATH 中的 Java | **1.8.0_201** | ❌ 不满足 Boot 3，需用 JDK 21 |
| JDK 21 | `C:\Users\小鱼\.jdks\ms-21.0.12.1` | ✅ 已安装 |
| 其他 JDK | corretto-17、ms-11 | 备用 |
| Maven | 3.8.8，运行在 JDK 8 | ⚠️ 版本够用，但构建时需切到 JDK 21 |
| Python（默认） | 3.10.1 | ⚠️ 不用于 AI 服务，交给 uv 管理 |
| uv | 0.13.1 | ✅ |
| uv 可装 Python | 3.14.8 可下载 | ✅ 开工前执行 `uv python install 3.14` |
| SSH 私钥 | `C:\Users\小鱼\.ssh\id_ed25519_vm` | ✅ 存在 |

### 结论

- **IDEA 必须把 Project SDK 和 Maven Runner JRE 都设为 JDK 21**
- 命令行构建需显式 `JAVA_HOME` 指向 JDK 21
- Python 服务用 uv 建独立环境，不动系统 3.10

---

## 2. 项目状态

| 项 | 现状 | 建议 |
|---|---|---|
| Git 仓库 | **不是 git 仓库** | ❌ 改造前先 `git init` 并提交当前版本 |
| 构建产物 | `target/` 已存在 | 可删或忽略 |
| 文档 | 无 | 已新增 `PLAN.md` + `docs/` |
| 测试 | 仅 `HmDianPingApplicationTests` | 后续按阶段补集成测试 |

---

## 3. 配置风险（已确认）

| 位置 | 内容 | 风险 |
|---|---|---|
| `application.yaml` | MySQL `root / 1234567890` | 明文密码 |
| `application.yaml` | Redis 密码 `123321` | 明文密码 |
| `RedissonConfig.java` | `redis://192.168.100.128:6379` + 密码 | 硬编码地址与密码 |
| `SystemConstants.java` | `D:\nginx-hmdp\html\hmdp\imgs\` | 硬编码 Windows 路径 |
| `application.yaml` | `serverTimezone=UTC` | 与国内时区不符 |
| `CacheClient.java:8` | `com.sun.xml.internal.*` | JDK 21 编译失败 |

---

## 4. 数据库脚本

`src/main/resources/db/hmdp.sql`：

- 来源 **MySQL 5.6.22**
- 导入 MySQL 8 会有显示宽度警告（`int(8)` / `bigint(20)`），不阻断
- 可选：导入前用 `sed` 去掉显示宽度（见 [upgrade-manifest.md](upgrade-manifest.md) 第 5 节）

---

## 5. 中间件连通性（待你确认）

从当前会话检测 `192.168.100.128` 的 3306 / 6379 / 5432 / 19530 / 5672 全部不可达。
这**不能直接判定 VM 宕机**——当前会话可能处于禁网沙箱，或 VM 未启动。

请在本机 PowerShell 执行确认：

```powershell
Test-NetConnection 192.168.100.128 -Port 6379
Test-NetConnection 192.168.100.128 -Port 5432
Test-NetConnection 192.168.100.128 -Port 19530
```

预期参考（来自历史环境记录）：

| 服务 | 端口 | 预期 |
|---|---|---|
| Redis | 6379 | 通（hm-dianping 正在用） |
| PostgreSQL 16 | 5432 | 通（安心保在用） |
| Milvus | 19530 | 通（安心保在用） |
| RabbitMQ | 5672 | **未部署，Phase 1 新增** |
| MySQL | 3306 | hm-dianping 当前连的是本机 `127.0.0.1:3306` |

> 注意：VM 只有 **2 核 / 3.7G**，已跑 MySQL + PG + Milvus + MinIO + etcd + attu + 安心保三件套。
> 再加 RabbitMQ 前建议先看 `docker stats`；开发期 Java/Python 跑 Windows 本机。

---

## 6. 开工前需你确认的 5 件事

1. **git**：是否同意我先 `git init` 并提交当前原始版本（作为回滚点）？
2. **JDK 21**：IDEA 里把 Project SDK 与 Maven Runner 都设为 `ms-21.0.12.1`，可以吗？
3. **Python 3.14**：运行 `uv python install 3.14`（仅 uv 管理，不影响系统 3.10），可以吗？
4. **MySQL**：hm-dianping 继续用本机 `127.0.0.1:3306`，还是统一迁到 VM 的 `hm-mysql` 容器？
5. **VM 端口**：按第 5 节命令确认 6379 / 5432 / 19530 是否可达，把结果告诉我。

确认后进入 Phase 0，我先产出 `pom.xml` 与 `application.yml`，你粘贴编译。
