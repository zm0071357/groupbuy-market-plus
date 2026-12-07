# 内部运营服务

内部运营后端提供本地账号、Sa-Token 登录会话、角色权限、参数配置和审计。运营服务使用 JDK 17、Spring Boot 2.7.18、MyBatis 和 MySQL，Redis 保存登录会话。

| 模块 | 职责 |
| --- | --- |
| `groupbuy-ops-api` | 请求和响应协议 |
| `groupbuy-ops-trigger` | HTTP 接口和 Sa-Token 权限适配 |
| `groupbuy-ops-domain` | 登录、账号管理、授权、审计与参数配置的业务规则，以及仓储和出站端口 |
| `groupbuy-ops-infrastructure` | MyBatis 持久化、数据库事务、BCrypt 密码摘要和核心服务 HTTP 适配 |
| `groupbuy-ops-types` | 统一错误码 |
| `groupbuy-ops-app` | 应用启动、数据源与 Redis 装配和测试 |

## 数据与会话

运营服务与核心服务共用 `groupbuy-market-plus`。首次部署执行[共享库初始化 SQL](../db/init.sql)，建好账号、角色、权限、账号角色、角色权限和审计表，并预置运营角色与权限。已有核心库且未部署运营服务时，在同一库先执行[系统管理迁移](db/migration/2026-12-04-1-ops-system.sql)，再执行[参数配置权限迁移](db/migration/2026-12-04-2-ops-parameter-config.sql)。

系统管理只授予超级管理员。开发者和运营可登录查看自己的身份，执行参数配置中已授权的操作。超级管理员读取全量权限目录。账号停用、密码重置、角色变更都会更新会话版本，旧令牌在下一次受保护请求时失效。管理事务串行检查至少还有一个启用的超级管理员。

| 角色 | 编码 | 业务模块授权范围 |
| --- | --- | --- |
| 超级管理员 | `SUPER_ADMIN` | 所有模块 |
| 开发者 | `DEVELOPER` | 参数配置 |
| 运营 | `OPERATOR` | 参数配置、运营配置 |

| 环境变量 | 说明 |
| --- | --- |
| `GROUPBUY_OPS_PORT` | HTTP 端口，默认 8092 |
| `GROUPBUY_OPS_DB_URL` | 指向核心服务使用的同一个 MySQL 实例及库，例如 `jdbc:mysql://localhost:3306/groupbuy-market-plus` |
| `GROUPBUY_OPS_DB_USERNAME`、`GROUPBUY_OPS_DB_PASSWORD` | 运营服务访问共享库的数据库账号和密码 |
| `GROUPBUY_OPS_REDIS_HOST`、`GROUPBUY_OPS_REDIS_PORT`、`GROUPBUY_OPS_REDIS_DATABASE` | 运营服务 Redis，端口和逻辑库默认 6379、0 |
| `GROUPBUY_OPS_REDIS_USERNAME`、`GROUPBUY_OPS_REDIS_PASSWORD`、`GROUPBUY_OPS_REDIS_SSL` | Redis 认证与 TLS 配置 |
| `GROUPBUY_OPS_BOOTSTRAP_USERNAME`、`GROUPBUY_OPS_BOOTSTRAP_PASSWORD` | 首次启动创建超级管理员，两项同时由部署侧注入 |

首次启动前由部署侧提供初始化账号和密码，已有启用的超级管理员时跳过初始化。初始化成功后移除这两个部署变量。密码至少 6 个字符，UTF-8 编码后最多 72 字节。每个账号可分配一个或多个预置角色。运营 Redis 使用独立实例或独立逻辑库。

在仓库根目录运行：

```bash
mvn -f groupbuy-ops/pom.xml clean verify
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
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

## 参数配置

启动运营服务时，设置 `GROUPBUY_CORE_BASE_URL`（核心服务地址，例如 `http://127.0.0.1:8091`）及 `GROUPBUY_CORE_ADMIN_TOKEN`（与核心服务的 `GROUPBUY_ADMIN_TOKEN` 对应）。浏览器仍发送运营用户会话令牌。

以下路径均基于 `/ops/api/v1/config`。

| 方法和路径 | 请求 | 权限 |
| --- | --- | --- |
| GET `/malls` | 字符串游标 `afterMallId`、页大小 `limit` | `config:mall:list` |
| POST `/malls` | `mallId`、`name`、`callbackUrl` | `config:mall:register` |
| PUT `/malls/{mallId}/profile` | `name`、`callbackUrl` | `config:mall:update` |
| PUT `/malls/{mallId}/enabled` | `enabled` | `config:mall:enable` |
| POST `/malls/{mallId}/rotate-credential` | 无请求体 | `config:mall:rotate-credential` |
| GET `/dcc` | 无请求参数 | `config:dcc:list` |
| PUT `/dcc/{key}` | `value`（字符串） | `config:dcc:update` |

开发者和运营拥有商城查询、商城资料修改和 DCC 查询权限。超管拥有全量权限。资料和启停采用独立写入，避免编辑资料时覆盖启停状态。登记和轮换响应只在签发时返回凭证明文。审计保存操作者、目标、动作及处理结果。

`E1006` 表示核心服务不可用。收到 `E1007` 时，根据响应提示处理。写入结果未知时，先核对状态再决定是否重试。若提示 DCC 已保存但刷新通知发送失败，可核对后保存同一个值补发通知。DCC 保存成功表示配置已持久化且刷新通知已发出，各实例异步刷新。 [核心服务 DCC 说明](../groupbuy-core/README.md#全局动态参数)

## 商城入驻

已有数据库先执行核心的[商城入驻登记迁移](../groupbuy-core/db/migration/2026-12-07-1-mall-onboarding.sql)，再执行运营的[入驻申请迁移](db/migration/2026-12-07-1-mall-onboarding.sql)及当前版本的[运营权限迁移](db/migration/2026-12-07-3-ops-platform-permissions.sql)。先升级拼团核心，再启动运营服务。

运营人员审核入驻申请并记录测试环境联调结果。正式开通前，部署人员按商城编号在核心服务设置 `GROUPBUY_MALL_WEBHOOK_SIGNING_KEYS`，并验证成团、退款回调的签名及退款结果上报。超管在联调通过后登记并开通商城。登记超时时，刷新后可重试同一申请，核心会返回已登记的结果。如果首次凭据响应丢失，通过原商城配置页面轮换并交付新凭据。商城标识已被其他接入占用时，申请返回驳回原因，申请人可换一个标识重新提交。

- `/ops/api/v1/onboarding/applications` 提供入驻申请列表、详情，以及审核、联调记录和开通操作。

未来商家后端可通过内网接口 `/internal/merchant/v1` 提交申请、补交和查询进度。设置至少 32 个字符的 `GROUPBUY_OPS_MERCHANT_SERVICE_TOKEN` 用于 Bearer 认证，并传入已确认的 `X-Merchant-Actor-Id`。

## 平台大促

已有数据库执行[平台大促迁移](db/migration/2026-12-07-2-platform-campaign.sql)。

- `/ops/api/v1/campaigns` 提供大促草稿、发布和结束操作。报名结束时间不得晚于活动开始时间。已发布的大促规则固定。
