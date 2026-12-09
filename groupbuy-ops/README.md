# 团一团运营后端

通过 `ddd-project-init` 的 `create-ddd-project.sh` 生成，模板为 `ddd-scaffold-std-jdk17:1.8`。Java 根包为 `groupbuy.ops`。

## 模块边界

- `api` 定义 HTTP 契约与 DTO，`trigger` 实现契约并转换请求。
- `case` 编排用例，`domain` 实现业务规则并定义仓储和出站端口。
- `infrastructure` 实现 MyBatis 仓储、密码校验和 Redis 会话适配。DAO 接口声明映射方法，SQL 与结果映射放在 `app/src/main/resources/mybatis/mapper/`。
- `app` 负责 Spring Boot 装配，`types` 提供共享错误码等类型。

## 系统管理

`/ops/api/v1/auth` 提供登录、当前账号和退出。后续请求使用 `Authorization: Bearer <token>`。系统管理覆盖用户列表、创建、启停、密码重置、角色分配、预置角色和权限查询，以及已有的审计查询接口。

停用或管理员重置密码后，全部旧会话在各自下一次请求返回 HTTP 401，重新启用账号不会恢复旧会话。改角色保留登录态，后续请求按最新权限判定，无权时返回 HTTP 403。当前登录和会话响应发布已上线的系统管理和商城入驻权限。已接入商城管理、大促、运营概览和全局参数接口随各自业务恢复。

## 商城入驻

商城开发者登录团一团商家平台后提交本人申请，运营负责审核与记录联调结果，超级管理员负责开通。正式开通均关联申请编号。首次申请提交商城名称、联系人、联系方式和 HTTPS 回调地址。运营审核通过后，平台分配 `mallId`。驳回后可以用原申请编号补交。修改尚未冻结的待开通申请的回调地址会使旧联调结果失效，运营须对新地址重新联调。

运营页面使用 `/ops/api/v1/onboarding/applications`。列表和详情需要 `onboarding:application:list`，审核与联调需要 `onboarding:application:review`，开通需要超级管理员与 `onboarding:application:commission`。`POST /{id}/approve`、`/reject`、`/commission`、`/open` 都发送页面读取到的 `version`。驳回同时发送 `reason`，联调发送 `passed` 和 `note`。版本冲突时刷新详情。`openingPending` 为真时申请资料已冻结，超管可刷新后沿原申请重试开通。核心使用原 `registrationId` 核对登记。凭证只由首次成功登记响应返回，后续如需复发，走正式商城凭证轮换流程。

商家后端调用 `/internal/merchant/v1/onboarding/applications`，携带 `Authorization: Bearer <服务凭证>` 和从自身会话取得的 `X-Merchant-Actor-Id`。内部入口支持 `POST` 首次提交、`GET` 列表、`GET /{id}` 详情、`POST /{id}/resubmit` 补交和 `PUT /{id}/callback` 更新回调地址。补交和地址更新须携带当前申请的 `version`，读取旧版本时刷新申请后再提交。首次提交须携带 `Idempotency-Key`，最长 64 字符，允许字母、数字、点、下划线和连字符。同一申请人用同一键重试时，要提交首次请求的相同资料。列表用 `afterId` 和 `limit` 作升序分页，单页上限 100。申请状态为 `PENDING_REVIEW`、`REJECTED`、`PENDING_OPEN`、`OPENED`。待确认期间保持 `PENDING_OPEN` 并返回 `openingPending: true`。

部署侧为运营设置 `GROUPBUY_OPS_MERCHANT_SERVICE_TOKEN`，值须与商家后端配置的服务凭证一致。设置 `GROUPBUY_CORE_BASE_URL` 和 `GROUPBUY_CORE_ADMIN_TOKEN`，后者与核心的 `GROUPBUY_ADMIN_TOKEN` 一致。两个凭证各自使用至少 32 个可打印的非空格 ASCII 字符。内部路由部署在受控网络。核心登记编号冲突时返回 `E1008`，保留原申请的冻结资料。维护人员先以 `registration_id` 和 `mall_id` 在核心核对占用关系和在途结果。核心确认同一登记标识对应的商城已登记并启用后，沿原申请重试。确需修复编号时，先停用本申请的开通操作并备份申请和核心记录，确认原登记标识没有已提交或在途的开通请求。在维护事务中保留原 `registration_id`，核对并更换未占用的 `mall_id`，清除冻结和联调结果并递增申请版本。恢复操作后先对修复后的编号重新联调，再开通。

旧库在上述历史建表和权限迁移后，停写并执行 [商城入驻恢复迁移](db/migration/2026-12-08-1-mall-onboarding-restore.sql)。原申请人标识、申请编号及商城编号保留。运营仍可处理历史申请，历史申请与新商家账号使用不同身份来源。历史申请若需转交新商家账号，维护人员核实原申请人与新账号归属后再建立关联。升级前备份申请和审计表，并检查历次开通结果。迁移保留已有开通开始或结果未确认记录的历史待开通资料，供超管重试。需要回退应用时保留已提交的新申请和原登记关系。只有在完成数据归档和核心对账之后，才可将数据库恢复到迁移前快照。

## 启动与测试

已有运营库沿用现有迁移和账号数据。历史建表脚本中的 `auth_version` 注释仍记录旧流程，当前运行规则以本页所述为准。新环境先按仓库初始化说明初始化数据库。服务默认使用 `8092`，启动时不执行数据库迁移。

设置 `GROUPBUY_OPS_DB_URL`、`GROUPBUY_OPS_DB_USERNAME`、`GROUPBUY_OPS_DB_PASSWORD`，以及 `GROUPBUY_OPS_REDIS_HOST` 等 Redis 配置。Redis 端口默认 `6379`，默认库为 `0`。首次部署可同时提供 `GROUPBUY_OPS_BOOTSTRAP_USERNAME` 和 `GROUPBUY_OPS_BOOTSTRAP_PASSWORD`，服务仅在没有可用超级管理员时初始化账号。

```bash
mvn -f groupbuy-ops/pom.xml clean verify
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
```

HTTP 回归使用 H2 的 MySQL 兼容模式和独立内存会话适配，覆盖会话规则、申请归属、状态变更、并发首次提交与开通结果重试。生产会话使用 Redis。
