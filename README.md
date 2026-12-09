# 团一团拼团中台

商城负责下单与支付，拼团中台负责活动试算、组队、锁单、结算和退单，并将成团和退款等结果通知商城。内部运营人员通过团一团工作台管理账号权限、商城接入与全局参数。

| 应用 | 职责 | 本地入口 | 文档 |
| --- | --- | --- | --- |
| `groupbuy-core` | 商城接入、活动配置、试算、交易与通知 | dev 默认端口 `8091` | [拼团服务与商城接入](groupbuy-core/README.md) |
| `groupbuy-ops` | 内部操作员账号、角色授权、商城入驻和审计 | 默认端口 `8092` | [内部运营服务](groupbuy-ops/README.md) |
| `groupbuy-ops-web` | 运营登录、系统管理与商城入驻页面 | Vite 启动后打印的地址 | [团一团运营前端](groupbuy-ops-web/README.md) |
| `groupbuy-merchant` | 商城开发者邮箱注册、登录及本人入驻申请 | 默认端口 `8093` | [商城接入恢复方案](docs/superpowers/plans/2026-12-08-mall-onboarding-restore.md) |
| `groupbuy-merchant-web` | 商城开发者注册及入驻申请页面 | Vite 启动后打印的地址 | [商家平台一期计划](docs/superpowers/plans/2026-12-07-merchant-platform.md) |

三个后端服务拥有独立 Maven 工程和运行配置，根 POM 聚合构建。运营前端与商家前端独立构建，通过各自后端访问商城入驻能力。

## 构建

使用 JDK 17 和 Maven，在仓库根目录执行。

```bash
mvn clean package -DskipTests
mvn -f groupbuy-core/pom.xml clean package -DskipTests
mvn -f groupbuy-ops/pom.xml clean verify
mvn -f groupbuy-merchant/pom.xml clean verify
```

- 核心服务产物为 `groupbuy-core/groupbuy-core-app/target/groupbuy-core-app.jar`。
- 运营服务产物为 `groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar`。
- 商家服务产物为 `groupbuy-merchant/groupbuy-merchant-app/target/groupbuy-merchant.jar`。

使用 Node.js 22.12 或更高版本构建运营前端，产物位于 `groupbuy-ops-web/dist/`。

```bash
npm --prefix groupbuy-ops-web ci
npm --prefix groupbuy-ops-web run build
npm --prefix groupbuy-merchant-web ci
npm --prefix groupbuy-merchant-web run build
```

## 初始化数据库

核心服务和运营服务共用 MySQL 8 的 `groupbuy-market-plus` 库。首次部署时，在仓库根目录用有建库和建表权限的账号执行[初始化 SQL](db/init.sql)。

```bash
mysql --default-character-set=utf8mb4 -u bootstrap_user -p < db/init.sql
```

脚本创建核心和运营表，并写入运营角色和权限。首个超级管理员由运营服务启动时创建。两个服务的 JDBC 地址应指向同一个 MySQL 实例和库，可以使用各自的数据库账号。

已有数据库按版本执行尚未应用的迁移，保留现有表和数据。若已有独立运营库，先备份，在停止运营写入后将 6 张 `ops_*` 表的结构和数据迁到共享库，保留账号 ID、密码摘要、角色关联和审计记录。确认数据完整后再修改 `GROUPBUY_OPS_DB_URL`。迁移前核对目标库是否已有同名运营表，避免与预置角色和权限冲突。

## 本地启动

1. 初始化 MySQL 共享库，按[拼团服务配置](groupbuy-core/README.md#快速开始)准备核心服务所需的 MySQL、Redis 和 RabbitMQ。
2. 按[运营服务配置](groupbuy-ops/README.md#数据与会话)设置数据库、Redis 和首个超级管理员的初始化凭据。参照下方参数配置说明，将运营服务指向核心服务。
3. 构建完成后，在仓库根目录分别启动两个后端，再启动运营前端。

```bash
java -jar groupbuy-core/groupbuy-core-app/target/groupbuy-core-app.jar
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
npm --prefix groupbuy-ops-web run dev
```

打开 Vite 打印的地址，用初始化的超级管理员账号登录。前端开发代理默认将 `/ops/api` 转发到 `http://127.0.0.1:8092`，可用 `GROUPBUY_OPS_API_TARGET` 指定其他运营后端地址。

## 商城接入试点

商城开发者通过商家平台的邮箱验证码注册，提交并查看本人申请。运营审核通过时分配 `mallId`，运营确认当前地址的联调结果后由超级管理员开通。商家账号由商城发放，随店铺授权在后续批次恢复。

已有数据库先执行历史入驻和运营权限迁移，再执行[运营入驻恢复迁移](groupbuy-ops/db/migration/2026-12-08-1-mall-onboarding-restore.sql)。商家服务使用的数据库依次执行[账号迁移](groupbuy-merchant/db/migration/2026-12-08-1-merchant-account.sql)和[提交幂等迁移](groupbuy-merchant/db/migration/2026-12-08-2-onboarding-submission.sql)。本地共享库可用上文的初始化 SQL 一次建表。升级前备份入驻、登记和审计数据，保留历史申请编号及核心登记标识。

运营服务配置 `GROUPBUY_OPS_MERCHANT_SERVICE_TOKEN`。商家服务配置同值的 `GROUPBUY_MERCHANT_OPS_SERVICE_TOKEN`，并通过 `GROUPBUY_MERCHANT_OPS_BASE_URL` 指定运营服务地址。发信、数据库和缓存配置见[商家服务配置](groupbuy-merchant/groupbuy-merchant-app/src/main/resources/application.yml)。

```bash
java -jar groupbuy-merchant/groupbuy-merchant-app/target/groupbuy-merchant.jar
npm --prefix groupbuy-merchant-web run dev
```

商家前端开发代理将 `/merchant/api` 转发到商家后端，部署时由同源反向代理配置该路径。联调依次验证邮箱注册、提交、审核、联调、开通与结果查询。

## 内部运营工作台

超级管理员可访问系统管理下的用户管理、角色管理、权限管理和菜单管理。运营按授权查看、审核和记录商城入驻联调结果，超级管理员负责开通。侧栏按当前账号权限显示已开放入口。

首次启动运营服务前，配置 MySQL、Redis 和首个超级管理员的初始化凭据。账号、角色和审计数据由运营服务管理，商城接入、活动及交易数据由核心服务管理。 [运营服务启动与接口说明](groupbuy-ops/README.md)

运营开通商城前，设置 `GROUPBUY_CORE_BASE_URL`（本地默认 `http://127.0.0.1:8091`）和 `GROUPBUY_CORE_ADMIN_TOKEN`。后者应与核心服务的 `GROUPBUY_ADMIN_TOKEN` 一致。运营工作台按入驻申请办理开通。已接入商城管理、全局 DCC、大促及运营概览随各自批次恢复。 [接口和权限说明](groupbuy-ops/README.md#商城入驻)
