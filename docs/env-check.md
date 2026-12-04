# 环境核查报告

> 核查时间：2026-11-28（Phase 0 初始核验）
> 核查范围：本机工具链、项目状态、配置风险、中间件连通性

---

## 1. 本机工具链

| 项 | 现状 | 结论 |
|---|---|---|
| PATH 中的 Java | **1.8.0_201** | ❌ 不满足 Boot 3，构建时需用 JDK 21 |
| JDK 21 | `C:\Users\小鱼\.jdks\ms-21.0.12.1` | ✅ 已安装 |
| 其他 JDK | corretto-17、ms-11 | 备用 |
| Maven | 3.8.8，默认运行在 JDK 8 | ⚠️ 版本够用，构建时需切到 JDK 21 |
| Python（默认） | 3.10.1 | ⚠️ 不用于 AI 服务，交给 uv 管理 |
| uv | 0.13.1 | ✅ |
| uv 管理的 Python | **3.14.8 已安装** | ✅ 已执行 `uv python install 3.14` |
| SSH 私钥 | `C:\Users\小鱼\.ssh\id_ed25519_vm` | ✅ 可免密登录 VM |

---

## 2. 项目状态

| 项 | 现状 | 说明 |
|---|---|---|
| Git 仓库 | 已初始化 | 基线提交 `d12a1db` → 重写为 `1370f1e` |
| GitHub | 已推送 | `https://github.com/YHXxiaoyu/shiwei-ai-platform`（公开） |
| 提交署名 | `xiaoyu <173817154+YHXxiaoyu@users.noreply.github.com>` | 用 GitHub noreply 邮箱，避免 GH007 |
| 文档 | `PLAN.md` + `docs/` | 已建立 |
| 构建产物 | `target/` 已忽略 | — |
| 测试 | 仅 `HmDianPingApplicationTests` | 后续按阶段补集成测试 |

---

## 3. 配置风险（待 Phase 0.4 处理）

| 位置 | 内容 | 风险 |
|---|---|---|
| `application.yaml` | MySQL `root / 1234567890` | 明文密码 |
| `application.yaml` | Redis 密码 `123321` | 明文密码 |
| `RedissonConfig.java` | `redis://192.168.100.128:6379` + 密码 | 硬编码地址与密码 |
| `SystemConstants.java` | `D:\nginx-hmdp\html\hmdp\imgs\` | 硬编码 Windows 路径 |
| `application.yaml` | `serverTimezone=UTC` | 与国内时区不符 |
| `CacheClient.java:8` | `com.sun.xml.internal.*` | JDK 21 编译失败 |

---

## 4. 数据库迁移结果（已完成）

已将 `src/main/resources/db/hmdp.sql` 导入 VM 的 `hm-mysql` 容器：

| 项 | 值 |
|---|---|
| 地址 | `192.168.100.128:3306` |
| 库 | `hmdp`（utf8mb4 / utf8mb4_unicode_ci） |
| 用户 | `hmdp` / `hmdp2026pass` |
| 表数量 | 11 |
| 数据量 | shops 14 · users 1005 · vouchers 1 · blogs 4 |

**踩坑记录**：dump 来自 MySQL 5.6，`tb_seckill_voucher.begin_time` 含
`DEFAULT '0000-00-00 00:00:00'`，MySQL 8 严格模式报 `ERROR 1067`。
解决：导入时先执行 `SET SESSION sql_mode=''`，并去掉 `int(20)` / `bigint(20)` 显示宽度。

重新导入命令：

```bash
{ echo "SET SESSION sql_mode='';"; \
  sed -E 's/int\([0-9]+\)/int/g; s/bigint\([0-9]+\)/bigint/g' src/main/resources/db/hmdp.sql; } \
| ssh -i ~/.ssh/id_ed25519_vm root@192.168.100.128 \
  "docker exec -i hm-mysql mysql -uroot -pinsurance123 --default-character-set=utf8mb4 hmdp"
```

> 注意：dump 里的 `DROP TABLE IF EXISTS` 会清空并重建表，重导前确认没有要保留的数据。

---

## 5. 中间件连通性（已验证）

SSH 到 VM 成功，9 个容器全部在线：

| 容器 | 状态 | 端口 |
|---|---|---|
| `hm-mysql` | Up 8 days (healthy) | 3306 |
| `hm-postgres` | Up (healthy) | 5432 |
| `hm-milvus` | Up (healthy) | 19530 / 9091 |
| `hm-etcd` | Up (healthy) | 2379 |
| `hm-minio` | Up (healthy) | 9000 / 9001 |
| `hm-backend` | Up | 8080 |
| `hm-agent` | Up | 8001 |
| `hm-frontend` | Up | 5173 |
| `deploy-attu-1` | Up | 3000 |

**RabbitMQ 尚未部署**，Phase 1 新增。

> VM 为 **2 核 / 3.7G**，已承载上述容器。开发期 Java / Python 跑 Windows 本机；
> 新增 RabbitMQ 前先看 `docker stats`，紧张时临时停掉 attu。

---

## 6. 已确认决策

1. **GitHub**：公开仓库 `YHXxiaoyu/shiwei-ai-platform`，基线已推送，远端/本地 SHA 一致。
2. **JDK**：IDEA 的 Project SDK 与 Maven Runner JRE 统一设为 `ms-21.0.12.1`（待你操作）。
3. **Python**：uv 已装 3.14.8，AI 服务用它建独立 venv，不动系统 3.10。
4. **MySQL**：统一使用 VM `hm-mysql`（见第 4 节）。
5. **VM**：已开机，容器健康；SSH 免密可用。

---

## 7. SSH 命令备忘

Git Bash 下用户名含中文会导致 `known_hosts` 写入失败，建议固定使用：

```bash
ssh -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null \
    -i ~/.ssh/id_ed25519_vm root@192.168.100.128
```
