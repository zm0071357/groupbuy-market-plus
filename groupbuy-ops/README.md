# 团一团开放平台后端

通过 `ddd-project-init` 的 `create-ddd-project.sh` 生成，模板为 `ddd-scaffold-std-jdk17:1.8`。启动入口为 `groupbuy.ops.Application`。运营和商城申请人能力部署在同一个进程中。

## 模块边界

- `api` 定义 HTTP 契约与 DTO，`trigger` 实现契约并转换请求。
- `case` 编排用例，`domain` 实现业务规则并定义仓储和出站端口。
- `infrastructure` 实现 MyBatis 仓储、密码校验和 Redis 会话适配。DAO 接口声明映射方法，SQL 与结果映射放在 `app/src/main/resources/mybatis/mapper/`。
- `app` 负责 Spring Boot 装配，`types` 提供共享错误码等类型。

## 统一认证

开放平台登录页使用 `/platform/api/v1/auth`。两个登录方式都通过后端定位账号，响应中的账号类型决定使用哪个会话查询接口。

| 路由 | 用途 |
| --- | --- |
| `POST /platform/api/v1/auth/login` | 用户名和密码登录。 |
| `POST /platform/api/v1/auth/login-code` | 请求已绑定邮箱或待激活邮箱的登录验证码。 |
| `POST /platform/api/v1/auth/login-by-email` | 已激活账号使用邮箱验证码登录。新商铺联系人收到账号名和首次设置密码所需的凭证。 |
| `POST /platform/api/v1/auth/activate` | 新联系人携带激活凭证和 `password` 设置密码，随后获得普通会话。 |
| `POST /ops/api/v1/auth/email/code`、`/email/bind` | 已登录的内部账号获取绑定验证码并确认邮箱绑定。 |
| `POST /merchant/api/v1/auth/registration-code`、`/register` | 商城开发者申请注册验证码并完成注册，账号保存后通知 8 位数字用户名。 |
| `POST /merchant/api/v1/auth/registration-notice` | 账号已创建时，凭注册邮箱和密码重发用户名通知。 |

运营和外部账号会话分别使用原有 `/ops/api/v1/auth/me`、`/merchant/api/v1/auth/me` 及各自的退出接口。待激活邮箱和已验证邮箱共用全平台唯一索引。用户名按字符串保存，前导零是用户名的一部分。

### 首次激活和商铺授权

审核开户时，平台为新联系人预留邮箱并分配 8 位数字用户名。联系人首次验证邮箱后，从登录响应读取 `username` 和 `activationToken`。将激活凭证放在 `Authorization: Bearer <activationToken>`，请求 `/platform/api/v1/auth/activate`，请求体包含 `password`。密码须为 8 至 72 个 UTF-8 字节。凭证有效期为 10 分钟，密码初始化和首次开户授权在同一事务生效。已使用或过期的激活凭证返回 HTTP 401 和 `E2002`，联系人可重新获取邮箱验证码。

商铺审批使用已有的已验证外部账号时，现有角色、用户名和密码继续有效。每家新商铺须由本人确认。通过邮箱验证码登录且有待确认授权时，响应同时提供 `shopAccessToken`。该凭证有效期为 10 分钟，可在有效期内逐项确认本人授权。缺失有效邮箱证明时返回 HTTP 403 和 `E2015`。邮箱已归属于内部账号、未核实的历史商家账号或停用账号时，运营审批返回冲突，经核实后可沿原申请重试。

下列接口使用普通商家会话的 Bearer 凭证。分页以 `after` 为游标，默认值为 0。列表返回 `items` 和 `nextAfter`，其中商铺账号编号和游标均使用字符串。游标为空时已到最后一页。一页最多返回 100 家商铺，所属商城停用的商铺会从当前页过滤。

| 路由 | 用途 |
| --- | --- |
| `GET /merchant/api/v1/shops` | 读取本人有效的商铺授权。 |
| `GET /merchant/api/v1/shops/pending` | 读取待本人确认的商铺。 |
| `GET /merchant/api/v1/shops/{shopAccountId}` | 校验当前授权与商城状态后读取商铺。 |
| `POST /merchant/api/v1/shops/{shopAccountId}/accept` | 携带请求体中的 `shopAccessToken` 确认该商铺授权。 |

已撤销授权的商铺在账号的下一次请求中不可见。直接请求未获授权的商铺返回 HTTP 404，已获授权的商铺所属商城停用时返回 HTTP 403。

## 系统管理

`/ops/api/v1/auth` 提供登录、当前账号和退出。后续请求使用 `Authorization: Bearer <token>`。系统管理覆盖用户列表、创建、启停、密码重置、角色分配、预置角色和权限查询，以及已有的审计查询接口。账号 ID 为正整数，列表游标 `afterId` 从 0 开始，`limit` 范围为 1 至 100，默认 20。

停用或管理员重置密码后，全部旧会话在各自下一次请求返回 HTTP 401，重新启用账号不会恢复旧会话。改角色保留登录态，后续请求按最新权限判定，无权时返回 HTTP 403。当前登录和会话响应发布已上线的系统管理、商城入驻和已接入商城管理权限。大促、运营概览和全局参数接口随各自业务恢复。

运营退出先写入持久化任务，再撤销 Redis 会话。任务写入失败时返回 HTTP 500，会话可继续使用。撤销失败或结果不明时返回 HTTP 500，后台继续重试。撤销成功后返回 HTTP 200，若审计写入暂时失败，后台补记单条退出审计。任务完成后清除加密后的令牌，并保留 24 小时的去重标记。后台默认每 10 秒扫描一次，单次最多处理 32 条待执行任务，失败后任务延后 30 秒重试。

## 商城入驻

商城开发者登录团一团开放平台后提交本人申请，运营负责审核与记录联调结果，超级管理员负责开通。正式开通均关联申请编号。首次申请提交商城名称、联系人、联系方式和 HTTPS 回调地址。运营审核通过后，平台分配 `mallId`。驳回后可以用原申请编号补交。修改尚未冻结的待开通申请的回调地址会使旧联调结果失效，运营须对新地址重新联调。

运营页面使用 `/ops/api/v1/onboarding/applications`。列表和详情需要 `onboarding:application:list`，审核与联调需要 `onboarding:application:review`，开通需要超级管理员与 `onboarding:application:commission`。`POST /{id}/approve`、`/reject`、`/commission`、`/open` 都发送页面读取到的 `version`。驳回同时发送 `reason`，联调发送 `passed` 和 `note`。版本冲突时刷新详情。`openingPending` 为真时申请资料已冻结，超管可刷新后沿原申请重试开通。核心使用原 `registrationId` 核对登记。凭证只由首次成功登记响应返回，后续如需复发，走正式商城凭证轮换流程。

商城入驻页面使用 `/merchant/api/v1/onboarding/applications`，后端从商城申请人会话取得账号 ID，直接调用现有入驻用例。接口支持 `POST` 首次提交、`GET` 列表、`GET /{id}` 详情、`POST /{id}/resubmit` 补交和 `PUT /{id}/callback` 更新地址。首次提交携带页面生成的 `X-Submission-Id`，服务端复用对应的持久化幂等键。补交和地址更新须携带当前申请的 `version`。列表用 `afterId` 和 `limit` 作升序分页，单页上限 100。申请状态为 `PENDING_REVIEW`、`REJECTED`、`PENDING_OPEN`、`OPENED`。待确认期间保持 `PENDING_OPEN` 并返回 `openingPending: true`。

旧版商家服务回滚时仍可经受控网络调用 `/internal/merchant/v1/onboarding/applications`，沿用服务凭证、`X-Merchant-Actor-Id` 和旧的 `Idempotency-Key` 契约。

只在兼容旧版商家后端的回滚窗口内设置 `GROUPBUY_OPS_MERCHANT_SERVICE_TOKEN`，值与旧商家服务凭证一致。设置 `GROUPBUY_CORE_BASE_URL` 和 `GROUPBUY_CORE_ADMIN_TOKEN`，后者与核心的 `GROUPBUY_ADMIN_TOKEN` 一致。两个凭证各自使用至少 32 个可打印的非空格 ASCII 字符。内部路由部署在受控网络。核心登记编号冲突时返回 `E1008`，保留原申请的冻结资料。维护人员先以 `registration_id` 和 `mall_id` 在核心核对占用关系和在途结果。核心确认同一登记标识对应的商城已登记并启用后，沿原申请重试。确需修复编号时，先停用本申请的开通操作并备份申请和核心记录，确认原登记标识没有已提交或在途的开通请求。在维护事务中保留原 `registration_id`，核对并更换未占用的 `mall_id`，清除冻结和联调结果并递增申请版本。恢复操作后先对修复后的编号重新联调，再开通。

旧库在上述历史建表和权限迁移后，停写并执行 [商城入驻恢复迁移](db/migration/2026-12-08-1-mall-onboarding-restore.sql)。原申请人标识、申请编号及商城编号保留。运营仍可处理历史申请，历史申请与新商家账号使用不同身份来源。历史申请若需转交新商家账号，维护人员核实原申请人与新账号归属后再建立关联。升级前备份申请和审计表，并检查历次开通结果。迁移保留已有开通开始或结果未确认记录的历史待开通资料，供超管重试。需要回退应用时保留已提交的新申请和原登记关系。只有在完成数据归档和核心对账之后，才可将数据库恢复到迁移前快照。

## 已接入商城管理

运营端使用 `/ops/api/v1/config/malls`。正式商城资料和状态由核心保存，商城列表按 `afterMallId` 和 `limit` 分页。

| 路由 | 用途 |
| --- | --- |
| `GET /ops/api/v1/config/malls` | 查询商城编号、名称和启停状态。 |
| `POST /ops/api/v1/config/malls` | 用 `mallId`、`name` 登记商城，返回一次性凭证。 |
| `PUT /ops/api/v1/config/malls/{mallId}/profile` | 请求仅包含 `name`。 |
| `PUT /ops/api/v1/config/malls/{mallId}/enabled` | 用布尔值 `enabled` 设置接入状态。 |
| `POST /ops/api/v1/config/malls/{mallId}/rotate-credential` | 返回新凭证，轮换后旧凭证立即失效。 |

运营和开发人员可查看列表、修改名称。登记、启停和轮换限超级管理员。停用后禁止新增锁单，已有锁单可继续处理。交易回调地址由商城在开团锁单时提交。 商铺入驻审核回调使用正式入驻时保存的独立联调地址。直接登记的商城没有该地址，仍可使用开团时传址的团结果通知。

## 商城大促与店铺报名

商城运营和店铺使用商家平台会话。开通商城的申请人可从「商城大促」向已有商家账号分别授权发布与审核，授权仅在该商城生效。店铺端通过已确认的商铺授权选择本店商品、提交和撤回报名。开放平台运营账号继续负责商城入驻。

| 接口 | 用途 |
| --- | --- |
| `GET /merchant/api/v1/campaign-access` | 读取当前账号可访问的商城和操作权限 |
| `GET/PUT /merchant/api/v1/malls/{mallId}/campaign-grants` | 商城开通申请人查询或调整运营授权 |
| `/merchant/api/v1/malls/{mallId}/campaigns` | 运营草稿、发布、结束以及商品审核和强制下架 |
| `/merchant/api/v1/shops/{shopId}/campaigns` | 店铺查看大促、报名、撤回及下架本店商品 |
| `GET /merchant/api/v1/shops/{shopId}/campaign-products` | 查询核心当前已同步的本店商品 |

报名按商品保存。开场后的商品发布、业务冲突和系统重试由任务分别处理，重复请求沿用同一报名编号。提前结束和单品下架先停止本地后续发布，再调用核心关闭新开团和参团入口。若暂时无法确认核心操作结果，后台继续重试。商家侧可刷新结果或以原请求重试。

升级已有库时执行[商城大促迁移](db/migration/2026-12-14-2-mall-campaign-workflow.sql)，继承历史报名主键序列。部署时使用已有核心服务地址和独立的核心管理凭证，并启用商家平台。迁移保留历史平台大促与报名记录，新商城工作区查询按商城和商铺归属隔离。

## 数据升级

已有部署保留原 [商城开发者账号](db/migration/legacy-merchant/2026-12-08-1-merchant-account.sql) 和 [提交幂等映射](db/migration/legacy-merchant/2026-12-08-2-onboarding-submission.sql) 的迁移记录。尚未应用的环境先完成上述历史迁移，再按顺序执行[全局登录标识迁移](db/migration/2026-12-09-1-platform-login-identity.sql)和[登录标识回填](db/migration/2026-12-09-2-platform-login-backfill.sql)。回填使用 MySQL 客户端执行，执行账号须有该库的存储过程创建、执行和清理权限。若商城账号原先使用独立 MySQL，先完成[合并迁移方案](../docs/superpowers/plans/2026-12-09-merge-merchant-into-ops.md#数据和会话)的数据核对。迁移时保留原申请编号、登记标识和已有密码哈希，重复运行回填沿用原用户名。仅有历史验证依据的商城开发者邮箱可直接回填为已验证，历史发放的商家账号按实际验证状态处理。 对回填后仍未验证邮箱的存量商家账号，切流前通过已核实的账号交付渠道通知其用户名。仍无法确认归属的账号保留受控的旧邮箱密码登录流程，待核实后再切换。

升级前备份运营数据，登录标识迁移完成后执行[运营退出任务迁移](db/migration/2026-12-09-3-ops-logout-task.sql)。服务回滚时保留任务表和对应的密钥，确认待处理任务已经执行，或者在重新部署支持任务的版本后继续处理。

已有库继续按编号执行 [商铺入驻](db/migration/2026-12-10-1-shop-onboarding.sql)、[联系人激活](db/migration/2026-12-10-2-shop-contact-activation.sql)和[开户通知](db/migration/2026-12-10-3-shop-onboarding-notification.sql)迁移。前滚和回滚应用均保留这些增量数据。恢复旧版本时，待激活联系人仍由停用状态保护，重新部署支持激活的版本后即可继续处理。

已有库执行[商城管理权限文案迁移](db/migration/2026-12-14-1-mall-management-permissions.sql)。

## 启动与测试

已有运营库沿用现有迁移和账号数据。历史建表脚本中的 `auth_version` 注释仍记录旧流程，当前运行规则以本页所述为准。新环境先按仓库初始化说明初始化数据库。服务默认使用 `8092`，启动时不执行数据库迁移。

设置 `GROUPBUY_OPS_DB_URL`、`GROUPBUY_OPS_DB_USERNAME`、`GROUPBUY_OPS_DB_PASSWORD`，以及 `GROUPBUY_OPS_REDIS_HOST` 等 Redis 配置。Redis 端口默认 `6379`，默认库为 `0`。首次部署可同时提供 `GROUPBUY_OPS_BOOTSTRAP_USERNAME` 和 `GROUPBUY_OPS_BOOTSTRAP_PASSWORD`，服务仅在没有可用超级管理员时初始化账号。

使用部署侧密钥管理配置 `GROUPBUY_OPS_LOGOUT_ENCRYPTION_KEY`。密钥为 32 字节随机值的 Base64 编码，可用 `openssl rand -base64 32` 生成。同一环境的全部运营实例使用同一密钥，配置变更随应用重启生效。轮换前停止接收新的运营退出请求，等待旧密钥加密的待处理任务清空，再统一换钥并恢复请求。缺少密钥时，运营退出返回 HTTP 500。

开放平台启用商城开发者注册及邮件验证码时，设置 `GROUPBUY_MERCHANT_ENABLED=true`，沿用原商家 Redis 地址、认证与逻辑库设置，配置 `GROUPBUY_MERCHANT_VERIFICATION_HMAC_KEY`（至少 32 个 UTF-8 字节）、`GROUPBUY_MERCHANT_MAIL_FROM` 和 SMTP 地址、端口及认证。全新部署和切流后应分别验证邮件收发、旧密码登录及待确认开通重试。默认关闭商家能力时，运营账号密码登录照常使用。

生产反代按真实客户端地址限流时，配置 `GROUPBUY_OPS_FORWARD_HEADERS_STRATEGY=native` 和 `GROUPBUY_OPS_INTERNAL_PROXIES`（只匹配实际反代的地址）。在代理边界覆盖外部传入的 `X-Forwarded-For`，并限制应用端口只能由受信代理接入。用两个不同来源验证各自获得独立的发码额度。直连开发环境沿用默认 `none`。


```bash
mvn -f groupbuy-ops/pom.xml clean verify
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
```

HTTP 回归使用 H2 的 MySQL 兼容模式和独立内存会话适配，覆盖会话规则、申请归属、状态变更、并发首次提交与开通结果重试。生产会话使用 Redis。设置 `GROUPBUY_MERCHANT_TEST_REDIS_ADDRESS` 指向独立的 Redis 实例可运行 `MerchantAuthHttpIntegrationTest`，验证真实会话和验证码的生命周期。
