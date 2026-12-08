# 团一团运营后端

通过 `ddd-project-init` 的 `create-ddd-project.sh` 生成，模板为 `ddd-scaffold-std-jdk17:1.8`。Java 根包为 `groupbuy.ops`。

## 模块边界

- `api` 定义 HTTP 契约与 DTO，`trigger` 实现契约并转换请求。
- `case` 编排用例，`domain` 实现业务规则并定义仓储和出站端口。
- `infrastructure` 实现 MyBatis 仓储、密码校验和 Redis 会话适配。DAO 接口声明映射方法，SQL 与结果映射放在 `app/src/main/resources/mybatis/mapper/`。
- `app` 负责 Spring Boot 装配，`types` 提供共享错误码等类型。

## 第一批系统管理

`/ops/api/v1/auth` 提供登录、当前账号和退出。后续请求使用 `Authorization: Bearer <token>`。系统管理覆盖用户列表、创建、启停、密码重置、角色分配、预置角色和权限查询，以及已有的审计查询接口。

停用或管理员重置密码后，全部旧会话在各自下一次请求返回 HTTP 401，重新启用账号不会恢复旧会话。改角色保留登录态，后续请求按最新权限判定，无权时返回 HTTP 403。当前登录和会话响应对前端只发布系统管理权限，后续领域上线时再开放其菜单。商城接入、大促和全局参数接口待后续业务批次恢复。

## 启动与测试

已有运营库沿用现有迁移和账号数据。历史建表脚本中的 `auth_version` 注释仍记录旧流程，当前运行规则以本页所述为准。新环境先按仓库初始化说明初始化数据库。服务默认使用 `8092`，启动时不执行数据库迁移。

设置 `GROUPBUY_OPS_DB_URL`、`GROUPBUY_OPS_DB_USERNAME`、`GROUPBUY_OPS_DB_PASSWORD`，以及 `GROUPBUY_OPS_REDIS_HOST` 等 Redis 配置。Redis 端口默认 `6379`，默认库为 `0`。首次部署可同时提供 `GROUPBUY_OPS_BOOTSTRAP_USERNAME` 和 `GROUPBUY_OPS_BOOTSTRAP_PASSWORD`，服务仅在没有可用超级管理员时初始化账号。

```bash
mvn -f groupbuy-ops/pom.xml clean verify
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
```

HTTP 回归使用 H2 的 MySQL 兼容模式和独立内存会话适配，覆盖三条会话规则。生产会话使用 Redis。
