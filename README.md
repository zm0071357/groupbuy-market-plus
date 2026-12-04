# 拼团中台

| 应用 | 职责 | 文档 |
| --- | --- | --- |
| `groupbuy-core` | 商城接入、活动配置、试算、锁单、结算、退单和商城通知 | [拼团服务与商城接入](groupbuy-core/README.md) |
| `groupbuy-ops` | 内部操作员账号、角色授权、登录会话和审计 | [内部运营服务](groupbuy-ops/README.md) |

两个服务拥有独立 Maven 工程和运行配置，根 POM 聚合构建。后续运营前端放在同级的 `groupbuy-ops-web`，通过内部运营服务访问核心能力。

## 构建

使用 JDK 17 和 Maven，在仓库根目录执行。

```bash
mvn clean package -DskipTests
mvn -f groupbuy-core/pom.xml clean package -DskipTests
mvn -f groupbuy-ops/pom.xml clean verify
```

- 核心服务产物为 `groupbuy-core/groupbuy-market-plus-app/target/groupbuy-market-plus-app.jar`。
- 运营服务产物为 `groupbuy-ops/app/target/groupbuy-ops.jar`，默认端口为 `8092`。

## 内部运营一期

已提供本地登录、会话管理、账号启停、密码重置、角色分配、权限查询与审计。预置超级管理员、开发者和运营三个角色，系统管理权限仅授予超级管理员。

首次部署先在独立运营库执行[系统管理迁移](groupbuy-ops/db/migration/2026-12-04-1-ops-system.sql)，再配置 MySQL、Redis 和首个超级管理员的初始化凭据。账号、角色和审计数据由运营服务管理，商城接入、活动及交易数据由核心服务管理。 [运营服务启动与接口说明](groupbuy-ops/README.md)
