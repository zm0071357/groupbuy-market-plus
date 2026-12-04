# 内部运营服务

本期交付系统管理后端，包括本地账号、Sa-Token 登录会话、预置角色、操作权限和审计。运营服务使用 JDK 17、Spring Boot 2.7.18、MyBatis 和 MySQL，Redis 保存登录会话。

| 模块 | 职责 |
| --- | --- |
| `api` | 请求和响应协议 |
| `trigger` | HTTP 接口和 Sa-Token 权限适配 |
| `application` | 登录、创建账号、授予角色、停用和重置密码等用例 |
| `domain` | 账号、角色、权限及仓储契约 |
| `infrastructure` | MyBatis 持久化和 BCrypt 密码摘要 |
| `types` | 统一错误码 |
| `app` | 应用启动、数据源与 Redis 装配和测试 |

## 数据与会话

运营服务使用自己的数据库和数据库账号。首次部署在运营库执行 [系统管理迁移](db/migration/2026-12-04-1-ops-system.sql)，再启动应用。迁移建立账号、角色、权限、账号角色、角色权限和审计表，预置超级管理员、开发者、运营三个角色及系统管理权限点。

系统管理只授予超级管理员。开发者和运营可登录并查看自己的身份，参数配置和运营权限随对应功能发布时授予。超级管理员读取全量权限目录。账号停用、密码重置、角色变更都会更新会话版本，旧令牌在下一次受保护请求时失效。管理事务串行检查至少还有一个启用的超级管理员。

| 角色 | 编码 | 后续业务模块授权 |
| --- | --- | --- |
| 超级管理员 | `SUPER_ADMIN` | 所有模块 |
| 开发者 | `DEVELOPER` | 参数配置 |
| 运营 | `OPERATOR` | 参数配置、运营配置 |

| 环境变量 | 说明 |
| --- | --- |
| `GROUPBUY_OPS_PORT` | HTTP 端口，默认 8092 |
| `GROUPBUY_OPS_DB_URL`、`GROUPBUY_OPS_DB_USERNAME`、`GROUPBUY_OPS_DB_PASSWORD` | 运营服务 MySQL JDBC 地址和凭据 |
| `GROUPBUY_OPS_REDIS_HOST`、`GROUPBUY_OPS_REDIS_PORT`、`GROUPBUY_OPS_REDIS_DATABASE` | 运营服务 Redis，端口和逻辑库默认 6379、0 |
| `GROUPBUY_OPS_REDIS_USERNAME`、`GROUPBUY_OPS_REDIS_PASSWORD`、`GROUPBUY_OPS_REDIS_SSL` | Redis 认证与 TLS 配置 |
| `GROUPBUY_OPS_BOOTSTRAP_USERNAME`、`GROUPBUY_OPS_BOOTSTRAP_PASSWORD` | 首次启动创建超级管理员，两项同时由部署侧注入 |

首次启动前由部署侧提供初始化账号和密码，已有启用的超级管理员时跳过初始化。初始化成功后移除这两个部署变量。密码至少 12 个字符，UTF-8 编码后最多 72 字节。每个账号可分配一个或多个预置角色。运营 Redis 使用独立实例或独立逻辑库。

在仓库根目录运行：

```bash
mvn -f groupbuy-ops/pom.xml clean verify
java -jar groupbuy-ops/app/target/groupbuy-ops.jar
```

## 系统管理 API

以下路径均基于 `/ops/api/v1`。登录请求传 `username`、`password`，从成功响应的 `data.token` 取得令牌。其余请求使用 `Authorization: Bearer <token>`。未登录或会话失效返回 HTTP 401，缺少权限返回 HTTP 403。

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| POST | `/auth/login` | 登录 |
| POST | `/auth/logout` | 结束当前会话 |
| GET | `/auth/me` | 查看当前用户的角色、菜单和权限码 |
| GET | `/system/users` | 查询账号，支持 `afterId`、`limit` 游标分页 |
| POST | `/system/users` | 创建账号并分配角色 |
| PUT | `/system/users/{id}/enabled` | 启用或停用账号 |
| PUT | `/system/users/{id}/roles` | 替换账号所绑定的角色 |
| PUT | `/system/users/{id}/password` | 重置密码 |
| GET | `/system/roles` | 查询预置角色 |
| GET | `/system/permissions` | 查询系统权限目录 |
| GET | `/system/audit-logs` | 按游标查询登录和管理操作审计 |

创建账号请求示例：

```json
{
  "username": "developer-01",
  "displayName": "开发支持",
  "password": "<由管理员设置的临时密码>",
  "roles": ["DEVELOPER"]
}
```

审计保存操作人、动作、目标和结果。密码只存 BCrypt 摘要，登录令牌只在登录响应中返回。
