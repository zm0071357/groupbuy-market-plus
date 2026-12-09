# 团一团商家服务

商城开发者用邮箱验证码注册，注册成功后可登录商家平台并查看、提交本人商城入驻申请。商家使用所在商城发放的账号登录。商家端会话和运营端会话分别签发。

## 构建与启动

使用 JDK 17 和 Maven。新建共享 MySQL 8 库时执行根目录的 [初始化 SQL](../db/init.sql)。已有库依次应用商家[账号迁移](db/migration/2026-12-08-1-merchant-account.sql)和[发起申请的幂等迁移](db/migration/2026-12-08-2-onboarding-submission.sql)。迁移只创建商家表。下线新服务时可保留表和账号，以便恢复服务后继续使用。

```bash
mvn -f groupbuy-merchant/pom.xml verify
java -jar groupbuy-merchant/groupbuy-merchant-app/target/groupbuy-merchant.jar
```

商家服务默认监听 `8093`，端口可通过 `GROUPBUY_MERCHANT_PORT` 配置。配置在重启时载入。

| 配置 | 用途 |
| --- | --- |
| `GROUPBUY_MERCHANT_DB_URL` | 共享 MySQL 8 库连接地址。默认连接本地 `groupbuy-market-plus`。 |
| `GROUPBUY_MERCHANT_DB_USERNAME`、`GROUPBUY_MERCHANT_DB_PASSWORD` | 商家数据库账号。 |
| `GROUPBUY_MERCHANT_REDIS_ADDRESS` | 单节点 Redis 地址，默认 `redis://127.0.0.1:6379`。使用 TLS 时传 `rediss://` 地址。 |
| `GROUPBUY_MERCHANT_REDIS_USERNAME`、`GROUPBUY_MERCHANT_REDIS_PASSWORD`、`GROUPBUY_MERCHANT_REDIS_DATABASE` | Redis 认证与逻辑库，逻辑库默认为 0。 |
| `GROUPBUY_MERCHANT_VERIFICATION_HMAC_KEY` | 注册验证码摘要密钥。各实例配置一致，至少 32 个 UTF-8 字节。轮换后换发仍未使用的验证码。 |
| `GROUPBUY_MERCHANT_MAIL_FROM` | SMTP 服务允许的发件地址。 |
| `GROUPBUY_MERCHANT_SMTP_HOST`、`GROUPBUY_MERCHANT_SMTP_PORT` | SMTP 服务地址与端口。端口默认 587。 |
| `GROUPBUY_MERCHANT_SMTP_USERNAME`、`GROUPBUY_MERCHANT_SMTP_PASSWORD` | SMTP 凭据。 |
| `GROUPBUY_MERCHANT_SMTP_AUTH`、`GROUPBUY_MERCHANT_SMTP_STARTTLS`、`GROUPBUY_MERCHANT_SMTP_SSL` | 默认启用 SMTP 认证和 STARTTLS。SMTP 服务使用隐式 TLS 时开启 SSL，并按服务配置关闭 STARTTLS、调整端口。 |
| `GROUPBUY_MERCHANT_OPS_BASE_URL`、`GROUPBUY_MERCHANT_OPS_SERVICE_TOKEN` | 运营内网入口和服务凭证。商家侧令牌须与运营侧的 `GROUPBUY_OPS_MERCHANT_SERVICE_TOKEN` 一致。 |

验证码为六位数字，默认有效期 15 分钟、重发冷却 60 秒，同一版本最多输错 5 次。单邮箱默认每小时可发送 5 次，单来源 IP 默认每小时可请求 30 次。Redis 保存验证码的带密钥摘要、独立冷却记录及固定窗口限额。验证码、限额和会话键使用 `merchant:` 前缀，按各自有效期自动过期。会话默认有效期为 8 小时。配置项及单位见 [application.yml](groupbuy-merchant-app/src/main/resources/application.yml)。

发码限额默认使用服务端连接地址。经过反向代理时，按部署环境配置受信代理与客户端地址解析，并由代理覆盖转发头。

## 认证接口

以下接口均以 `/merchant/api/v1/auth` 为前缀，响应使用 `code`、`info`、`data` 字段，成功码为 `0000`。

| 方法及路径 | 请求与响应 |
| --- | --- |
| `POST /registration-code` | 传 `email`。受理后返回 `retryAfterSeconds`，已注册邮箱及发信限额沿用同一提示。 |
| `POST /register` | 传 `email`、`verificationCode` 和 `password`。返回 `token` 和 `user`。账号已创建但会话未签发时返回 `E2012`，可以用同一邮箱和密码登录。 |
| `POST /login` | 传 `email`、`password`。返回 `token` 和 `user`。 |
| `GET /me` | 使用 Bearer 令牌，返回当前 `user`。 |
| `POST /logout` | 使用 Bearer 令牌，退出本次会话。 |

运行 Redis 集成用例时，将 `GROUPBUY_MERCHANT_TEST_REDIS_ADDRESS` 指向隔离测试 Redis。用例通过 HTTP 入口验证账号状态、真实 Redis 行为和邮件内容，数据库使用 H2，邮件交给测试发送端。
