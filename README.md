# 拼团中台

| 应用 | 职责 | 文档 |
| --- | --- | --- |
| `groupbuy-core` | 商城接入、活动配置、试算、锁单、结算、退单和商城通知 | [拼团服务与商城接入](groupbuy-core/README.md) |
| `groupbuy-ops` | 内部操作员账号、角色授权、参数配置和审计 | [内部运营服务](groupbuy-ops/README.md) |
| `groupbuy-ops-web` | 运营登录、系统管理、商城接入及全局 DCC 页面 | [运营前端](groupbuy-ops-web/README.md) |

两个服务拥有独立 Maven 工程和运行配置，根 POM 聚合构建。运营前端 `groupbuy-ops-web` 独立构建，通过内部运营服务访问核心能力。

## 构建

使用 JDK 17 和 Maven，在仓库根目录执行。

```bash
mvn clean package -DskipTests
mvn -f groupbuy-core/pom.xml clean package -DskipTests
mvn -f groupbuy-ops/pom.xml clean verify
```

- 核心服务产物为 `groupbuy-core/groupbuy-core-app/target/groupbuy-core-app.jar`。
- 运营服务产物为 `groupbuy-ops/app/target/groupbuy-ops.jar`，默认端口为 `8092`。

使用 Node.js 22.12 或更高版本构建运营前端，产物位于 `groupbuy-ops-web/dist/`。

```bash
npm --prefix groupbuy-ops-web ci
npm --prefix groupbuy-ops-web run build
```

## 内部运营工作台

超级管理员可访问系统管理下的用户管理、角色管理、权限管理和菜单管理。开发者和运营可访问参数配置下的商城接入配置和全局 DCC。侧栏按当前账号权限显示入口。

首次部署先在独立运营库执行[系统管理迁移](groupbuy-ops/db/migration/2026-12-04-1-ops-system.sql)，再配置 MySQL、Redis 和首个超级管理员的初始化凭据。账号、角色和审计数据由运营服务管理，商城接入、活动及交易数据由核心服务管理。 [运营服务启动与接口说明](groupbuy-ops/README.md)

## 参数配置

运营服务通过核心服务的管理 API 读取和修改参数。开发者和运营可查看商城与全局 DCC，并修改商城名称和 HTTPS 回调地址。超级管理员可以登记、启停商城、轮换凭证及修改 DCC。

在系统管理迁移之后，在同一个运营库执行[参数配置权限迁移](groupbuy-ops/db/migration/2026-12-04-2-ops-parameter-config.sql)，再为运营服务设置 `GROUPBUY_CORE_BASE_URL` 和 `GROUPBUY_CORE_ADMIN_TOKEN`。启用 DCC 写入前，先升级所有核心服务实例。旧入口 `POST /dcc/config/update` 也需携带核心管理凭证。 [接口和权限说明](groupbuy-ops/README.md#参数配置)
