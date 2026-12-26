# 团一团运营后端

通过 `ddd-project-init` 的 `create-ddd-project.sh` 生成，模板为 `ddd-scaffold-std-jdk17:1.8`。启动入口为 `groupbuy.ops.Application`。开放平台、内部平台和商城申请人能力共用该服务。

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

内部平台通过 `POST /ops/api/v1/auth/login` 登录，登录及请求接口时携带 `X-Ops-Platform: INTERNAL`。登录账号须拥有 `platform:internal:access`，超级管理员随全量权限获得。外部运营会话及历史令牌默认归属开放平台。两种运营令牌分别在签发平台使用，内部平台每次请求都复核当前授权。商城开发者和商家继续使用开放平台的原认证接口。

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

停用或管理员重置密码后，全部旧会话在各自下一次请求返回 HTTP 401，重新启用账号不会恢复旧会话。改角色保留登录态，后续请求按最新权限判定，无权时返回 HTTP 403。 账号管理通过仓储在同一事务内写入账号、角色、统一登录名和对应审计。当前登录和会话响应发布已上线的系统管理、商城入驻、已接入商城管理和全局 DCC 权限。大促和运营概览接口随各自业务恢复。

运营退出先写入持久化任务，再撤销 Redis 会话。任务写入失败时返回 HTTP 500，会话可继续使用。撤销失败或结果不明时返回 HTTP 500，后台继续重试。撤销成功后返回 HTTP 200，若审计写入暂时失败，后台补记单条退出审计。任务完成后清除加密后的令牌，并保留 24 小时的去重标记。后台默认每 10 秒扫描一次，单次最多处理 32 条待执行任务，失败后任务延后 30 秒重试。

## 内部商城首任负责人

超级管理员登录内部平台，在「用户管理」创建账号，并单独分配「内部开发者」角色。该角色只使用内部平台，不能兼任其他运营角色。账号停用或移除该角色后，开发者失去内部商城访问权限，原商城归属仍保留，超级管理员可以继续管理。

登记体系内商城时，超级管理员从启用的内部开发者中选择首任负责人。登记时一并保存商城资料与负责人关联。开发者登录后只查看和编辑本人负责的商城，并在「接入配置」中分别维护交易通知和商城服务接口。启停、登记和轮换凭证由管理员执行。登记超时且结果不明时，先查询商城与负责人，再决定是否重试。

以下接口使用内部会话，并携带 `X-Ops-Platform: INTERNAL`。

| 路由 | 用途 |
| --- | --- |
| `GET /ops/api/v1/config/malls/internal-developers` | 超级管理员查询候选人。可按用户名或显示名称搜索，`query` 最多 64 字符，`limit` 默认为 20、最多 50。 |
| `POST /ops/api/v1/config/malls` | 登记时提交 `mallId`、`name` 和内部开发者的 `ownerAccountId`。交易通知留待登记后设置。 |
| `GET /ops/api/v1/config/malls/{mallId}` | 查询单个商城的接入配置，内部开发者的请求按首任负责人账号限制范围。 |
| `PUT /ops/api/v1/config/malls/{mallId}/notification` | 独立保存通知方式。HTTPS 提交 `notifyType: HTTP` 和 `callbackUrl`。MQ 只提交 `notifyType: MQ`，共用交换机和按商城、事件分配的路由键由系统决定。 |

## 商城入驻

开发者使用邮箱注册并提交商城名称、经营主体、网站及联系人。审核通过时，平台按原登记标识在拼团核心登记并启用商城。核心为新入驻商城随机分配 10 位数字字符串 `mallId`，首位为 1–9。申请人成为首任负责人。整团结果回调地址在商城开团锁单时传入。

开发者使用 `/merchant/api/v1/onboarding/applications` 提交和查询本人的申请。首次提交发送 `X-Submission-Id`，同一次提交的重试沿用原标识。驳回后使用 `POST /{id}/resubmit` 按当前版本补交。在审核及登记期间保留提交资料。列表按 `afterId` 和 `limit` 升序分页，单页最多 100 条。

运营使用 `/ops/api/v1/onboarding/applications`。查看需要 `onboarding:application:list`，审核需要 `onboarding:application:review`。审核通过和驳回分别调用 `POST /{id}/approve` 和 `POST /{id}/reject`，传入当前 `version`，驳回附带 `reason`。状态为 `PENDING_REVIEW`、`REJECTED`、`PENDING_ACTIVATION` 和 `ACTIVE`。登记结果待确认时刷新进度，通过原申请重试登记。核心已保存的编号会原样返回，OPS 在确认登记成功后保存并展示。核心登记标识冲突时，先用 `registration_id` 和 `mall_id` 在核心对账。

旧版商家服务在回滚窗口内可以继续调用受控网络的 `/internal/merchant/v1/onboarding/applications`，沿用服务凭证、`X-Merchant-Actor-Id` 和 `Idempotency-Key`。按部署约定配置 `GROUPBUY_CORE_BASE_URL` 和 `GROUPBUY_CORE_ADMIN_TOKEN`，后者与核心的 `GROUPBUY_ADMIN_TOKEN` 一致。

## 商城开发者协作

开发者可归属多个商城，每个商城的负责人和成员权限独立。负责人可向已注册或未注册的邮箱发出邀请，受邀者用该邮箱登录并验证后接受，邀请有效期为 72 小时。正常交接由负责人发起、接任人确认，原负责人保留普通成员关系并清空原授权。申诉交接由平台核验，接任人确认后移除原负责人在该商城的成员关系。

获授权的开发者调用 `POST /merchant/api/v1/developer-malls/{mallId}/credential` 签发密钥。响应只在本次展示凭证。新密钥为 32 个字符，字符范围为 `A–Z`、`a–z`、`0–9`、`_`、`-`。每次签发会轮换该商城的密钥，旧密钥立即失效。首任负责人可领取新商城的密钥。存量商城继续使用有效凭证，主动轮换后更新商城接入配置。

同一商城签发期间，如遇成员撤权或负责人交接，请等待本次签发处理结束后再操作。OPS 先在短事务中确认授权并保留签发顺序，再调用核心。若返回 `E2007`，本次签发结果仍待确认，商城应核对实际接入状态后再由获授权人员决定是否重新签发。客户端无需自动重试。

格式升级期间暂停商城登记和凭证签发。全部核心实例升级后，再部署 OPS 并恢复操作。若需回退 OPS，先用新版处理仍在等待确认且尚未保存商城编号的申请。已经签发新格式密钥后，核心回退版本需继续支持该格式以维持商城接入。

### 开放平台回调签名密钥

仅外部商城负责人和独立获授 `WEBHOOK_KEY` 的成员可用。旧的 `CREDENTIAL` 仅管理调用团一团的接口密钥，原成员和邀请权限不变。新增权限使用原成员权限列，无需修改 OPS 表结构。部署前先完成 [Core 密钥迁移和主密钥配置](../groupbuy-core/README.md#回调签名密钥管理)。

开发者登录后，以 `/merchant/api/v1/developer-malls/{mallId}/webhook-key` 为基础路径调用。OPS 从开发者会话提取操作人，读取时检查当前商城授权，写入时复用凭证签发预留，与权限变更、交接互斥。所有成功响应禁止缓存。

| 请求 | 参数和结果 |
| --- | --- |
| `GET` 基础路径 | 返回操作版本 `revision`、生效版本 `activeVersion`（可空）、待启用标识 `pending`、使用部署侧签名标识 `legacy`、主密钥已配置标识 `ready`、最后一次操作时间 `changedAt`（UTC 时间，未生成时为空）。无密钥内容。 |
| `POST /generate` | 提交状态中的版本，如 `{"revision":0}`。返回 `version` 和仅展示一次的 `secret`。替换原待启用密钥，当前签名不变。 |
| `POST /activate` | 确认部署完成后提交待启用版本，如 `{"revision":1}`。成功时 `data` 为空。 |

版本为非负整数。生成成功后 `version` 等于新的 `revision`，启用后操作版本再次递增。状态过期或预留冲突返回 `E2005`，先刷新并核对。缺少权限返回 `E2003`。收到 `E2007` 或写入超时后核对最新状态，明确已生成但未收到明文时，重新生成并部署后再启用。禁止将明文放入 URL、日志、浏览器持久存储或工单。

## 已接入商城管理

运营端使用 `/ops/api/v1/config/malls`。正式商城资料和状态由核心保存，商城列表按 `afterMallId` 和 `limit` 分页。运营端按已验证的会话平台约束商城范围，并使用服务凭证向核心传递该范围。

| 路由 | 用途 |
| --- | --- |
| `GET /ops/api/v1/config/malls` | 查询本平台商城编号、名称、启停状态和通知方式。 |
| `POST /ops/api/v1/config/malls` | 用 `mallId`、`name` 登记商城，内部商城同时绑定首任负责人，返回一次性凭证。 |
| `PUT /ops/api/v1/config/malls/{mallId}/profile` | 通过 `name` 修改商城名称。 |
| `PUT /ops/api/v1/config/malls/{mallId}/enabled` | 用布尔值 `enabled` 设置接入状态。 |
| `POST /ops/api/v1/config/malls/{mallId}/rotate-credential` | 返回新凭证，轮换后旧凭证立即失效。 |

运营和开发人员可查看列表、修改名称。登记、启停和轮换限超级管理员。停用后禁止新增锁单，已有锁单可继续处理。开放平台商城统一走 HTTPS，原有开团锁单时提交地址的方式继续可用。内部商城登记后的交易通知显示为待配置。完成 HTTPS 或 MQ 配置前无法开新团。修改投递方式对新开团生效，已有组队继续使用开团时保存的投递目标。商铺审核回调继续使用正式入驻时保存的独立联调地址。

## 全局 DCC

从运营后台「参数配置 → 全局 DCC」进入。开发者和运营可查询，超级管理员可保存。参数由核心服务保存和校验，包括试算降级、流量比例、结算黑名单与支付补报窗口（1–3600 秒）。

| 路由 | 用途 |
| --- | --- |
| `GET /ops/api/v1/config/dcc` | 查询参数保存值，未保存时返回核心默认值。 |
| `PUT /ops/api/v1/config/dcc/{key}` | 保存指定参数，请求体为 `{"value":"450"}`，响应返回 `{key,value}`。 |

保存会记录操作员、参数名和结果。收到 `E1007` 时，先刷新核对当前值和页面提示，再决定是否重试。核心凭证沿用 `GROUPBUY_CORE_ADMIN_TOKEN`。

## 商城大促与店铺报名

商城运营和店铺使用商家平台会话。开通商城的申请人可从「商城大促」向已有商家账号分别授权发布与审核，授权仅在该商城生效。店铺端通过已确认的商铺授权选择本店商品、提交和撤回报名。开放平台运营账号继续负责商城入驻。

| 接口 | 用途 |
| --- | --- |
| `GET /merchant/api/v1/campaign-access` | 读取当前账号可访问的商城和操作权限 |
| `GET/PUT /merchant/api/v1/malls/{mallId}/campaign-grants` | 商城开通申请人查询或调整运营授权 |
| `/merchant/api/v1/malls/{mallId}/campaigns` | 运营草稿、发布、结束以及商品审核和强制下架 |
| `/merchant/api/v1/shops/{shopId}/campaigns` | 店铺查看大促、报名、撤回及下架本店商品 |
| `GET /merchant/api/v1/shops/{shopId}/campaign-products` | 查询核心已登记的本店商品目录 |

报名按商品保存。开场后的商品发布、业务冲突和系统重试由任务分别处理，重复请求沿用同一报名编号。提前结束和单品下架先停止本地后续发布，再调用核心关闭新开团和参团入口。若暂时无法确认核心操作结果，后台继续重试。商家侧可刷新结果或以原请求重试。

升级已有库时执行[商城大促迁移](db/migration/2026-12-14-2-mall-campaign-workflow.sql)，继承历史报名主键序列。部署时使用已有核心服务地址和独立的核心管理凭证，并启用商家平台。迁移保留历史平台大促与报名记录，新商城工作区查询按商城和商铺归属隔离。

## 数据升级

升级两个运营入口时，先应用核心商城归属迁移和[内部平台访问权限迁移](db/migration/2026-12-24-1-ops-internal-platform-access.sql)，再执行[内部开发者角色迁移](db/migration/2026-12-24-2-ops-internal-developer.sql)。全量更新核心后再发布运营后端和页面。其他运营角色按实际授权通过 `ops_role_permission` 获得内部平台访问权限。

已有部署保留原 [商城开发者账号](db/migration/legacy-merchant/2026-12-08-1-merchant-account.sql) 和 [提交幂等映射](db/migration/legacy-merchant/2026-12-08-2-onboarding-submission.sql) 的迁移记录。尚未应用的环境先完成上述历史迁移，再按顺序执行[全局登录标识迁移](db/migration/2026-12-09-1-platform-login-identity.sql)和[登录标识回填](db/migration/2026-12-09-2-platform-login-backfill.sql)。回填使用 MySQL 客户端执行，执行账号须有该库的存储过程创建、执行和清理权限。若商城账号原先使用独立 MySQL，先完成[合并迁移方案](../docs/superpowers/plans/2026-12-09-merge-merchant-into-ops.md#数据和会话)的数据核对。迁移时保留原申请编号、登记标识和已有密码哈希，重复运行回填沿用原用户名。仅有历史验证依据的商城开发者邮箱可直接回填为已验证，历史发放的商家账号按实际验证状态处理。 对回填后仍未验证邮箱的存量商家账号，切流前通过已核实的账号交付渠道通知其用户名。仍无法确认归属的账号保留受控的旧邮箱密码登录流程，待核实后再切换。

升级前备份运营数据，登录标识迁移完成后执行[运营退出任务迁移](db/migration/2026-12-09-3-ops-logout-task.sql)。服务回滚时保留任务表和对应的密钥，确认待处理任务已经执行，或者在重新部署支持任务的版本后继续处理。

已有库继续按编号执行 [商铺入驻](db/migration/2026-12-10-1-shop-onboarding.sql)、[联系人激活](db/migration/2026-12-10-2-shop-contact-activation.sql)和[开户通知](db/migration/2026-12-10-3-shop-onboarding-notification.sql)迁移。前滚和回滚应用均保留这些增量数据。恢复旧版本时，待激活联系人仍由停用状态保护，重新部署支持激活的版本后即可继续处理。

已有库执行[商城管理权限文案迁移](db/migration/2026-12-14-1-mall-management-permissions.sql)。

新版入驻在已有迁移之后依次执行[商城申请升级](db/migration/2026-12-19-1-developer-mall-application.sql)、[商城成员迁移](db/migration/2026-12-19-2-developer-mall-membership.sql)和[凭证签发迁移](db/migration/2026-12-19-3-developer-mall-credential-issuance.sql)。升级采用维护窗口，先备份申请、账号、核心商城记录并暂停旧入口，再部署能够接收无回调登记的核心，随后切换 OPS 和前端。存量商城自动回填以旧申请的账号映射和已验证邮箱为依据。无法证明归属的存量商城由运营核验，原商城编号和密钥继续有效。

切换前核对结果未知的旧登记与核心记录。切换后使用原登记标识处理待登记申请。业务切换后，如需回退至旧版 OPS，先核对新增申请、成员及在途状态。旧版要求申请回调地址，新产生的无回调申请需要单独处理。保留增量表和核心登记结果，按核对后的迁移方案恢复。

已有库完成 2026-12-21 的迁移后，应用[活动监管](db/migration/2026-12-22-2-platform-activity-enforcement.sql)。数据库迁移完成后同批升级核心和 OPS，再部署前端。新库直接使用根目录初始化脚本。回退前应暂停配置和处置操作，核对所有待确认下架，并保留策略、处置及审计记录。滚动升级期间，应暂停旧应用上的活动写入。

活动监管独立于商城注册和活动开场开关。后台默认每 10 秒重试待确认的违规下架。配置 `groupbuy.ops.activity-enforcement.retry-scan-ms` 调整扫描间隔，单位为毫秒。测试可用 `groupbuy.ops.activity-enforcement.retry-enabled=false` 关闭扫表。

完成上述迁移后，继续执行[商城老带新资格查询迁移](db/migration/2026-12-22-3-mall-customer-profile.sql)。先配置部署侧地址白名单和密钥，再由已有老带新活动的商城录入各自的地址和凭证，之后切换核心服务。详见[老带新资格查询配置](#老带新资格查询配置)。

按活动配置老带新门槛还需应用活动门槛及组队快照迁移。见[老带新门槛](#老带新门槛)。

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

## 商铺单店工作区

首批开放店铺授权进入及业务查询。商城后台持有效接入凭证申请跳转，团一团在跳转签发、会话兑换和每次工作区业务请求前向商城核验授权。单店会话使用已有商家 Redis，数据查询使用可信核心管理入口。

| 配置 | 作用 |
| --- | --- |
| `GROUPBUY_MERCHANT_ENABLED` | 开启商家服务及工作区，默认关闭。 |
| `GROUPBUY_SHOP_SSO_WORKSPACE_URL` | 团一团前端工作区完整 URL，例如 `https://portal.example.com/workspace/shop`。 |
| `GROUPBUY_SHOP_SSO_VERIFICATION_ALLOWED_URLS` | 部署批准的完整 HTTPS 核验地址，多个地址用逗号分隔。空值时不开放外部核验。 |
| `GROUPBUY_SHOP_SSO_ENCRYPTION_KEY` | 32 字节 Base64 部署密钥，用于加密商城核验凭证。所有 OPS 实例使用同一密钥；更换密钥前安排凭证重新配置。 |
| `GROUPBUY_SHOP_OPS_BASE_URL`、`GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN` | 核心到 OPS 的内网地址与双方一致的转发凭证。 |
| `GROUPBUY_CORE_BASE_URL`、`GROUPBUY_CORE_ADMIN_TOKEN` | OPS 到核心的内网地址与已有管理凭证。 |

开发者在「我的商城」填写授权核验地址。开启 Bearer 时，首次配置或变更地址须提供该地址的新凭证。路由由同源代理将 `/workspace/api/**` 转发至 OPS，`/workspace/shop` 使用前端应用入口，内部转发和查询接口保留在受控网络。

已有数据库按编号执行本目录两份 `2026-12-21` 增量及核心活动索引迁移。回退时关闭商城侧跳转入口，撤回新接口路由，回滚应用版本并保留新增表和关联数据。联调顺序与错误语义见 [商铺接入协议](../docs/shop-sso-authorization-protocol.md)。

## 店铺自建日常拼团

商家工作区使用现有单店会话查询和修改日常拼团。有接入配置权限的开发者在「我的商城」登记搜索与复核接口，服务端使用部署侧允许的 HTTPS 地址调用商城。

| 配置 | 作用 |
| --- | --- |
| `GROUPBUY_SHOP_SKU_ALLOWED_URLS` | 部署侧批准的完整商城 SKU 搜索与复核 URL，逗号分隔。 |
| `GROUPBUY_SHOP_SKU_ENCRYPTION_KEY` | 用于加密商城商品服务凭证的 Base64 密钥，解码后 32 字节。 |
| `GROUPBUY_SHOP_DAILY_SCHEDULER_ENABLED` | 默认关闭。迁移、商城配置和联调完成后启用日常拼团开场及结束重试。 |

应用 [SKU 服务配置迁移](db/migration/2026-12-21-3-mall-sku-service.sql)、[日常活动排期迁移](db/migration/2026-12-21-4-shop-daily-activities.sql)及[核心日常活动生效迁移](../groupbuy-core/db/migration/2026-12-21-2-shop-daily-publication.sql)。回退应用前关闭新的日常活动写入口和排期任务，保留已生效活动、订单、核心生效记录和店铺排期。商城对接字段及错误处理见 [商城 SKU 服务协议](../docs/mall-sku-service-contract.md)。


## 用户资格查询配置

有接入配置权限的开发者在「我的商城 → 商城接入 → 用户资格查询」维护本商城接口。开启 Bearer 时，首次配置和变更地址须提交 32 至 512 个字符的凭证，原地址可提交新凭证轮换。查询和保存响应返回地址、单项开关和凭证是否已保存。

配置接口为 `GET /merchant/api/v1/developer-malls/{mallId}/customer-profile-service` 和同路径的 PUT。请求的 `profileUrl` 为完整 HTTPS 地址，最多 1024 个字符，不含用户信息、查询参数及片段。PUT 的 `credential` 只用于保存或轮换。成功响应包含 `profileUrl` 和 `credentialConfigured`。

| 核心与 OPS 共用配置 | 说明 |
| --- | --- |
| `GROUPBUY_MALL_CUSTOMER_PROFILE_ALLOWED_URLS` | 部署侧按商城批准的 HTTPS 地址。格式为 `mallId=https://…`，多条用逗号分隔。换用新地址时应先批准该商城的地址。 |
| `GROUPBUY_MALL_CUSTOMER_PROFILE_ENCRYPTION_KEY` | Base64 编码的 32 字节密钥，用于保护商城查询凭证。所有核心与 OPS 实例配置同一密钥。 |

已有库执行 [商城资格查询迁移](db/migration/2026-12-22-3-mall-customer-profile.sql)，新库使用根目录的初始化脚本。升级时先准备数据库和部署配置，再部署 OPS、录入已有商城的查询地址和凭证，随后切换核心服务。功能启用后，原全局配置仅供无商城归属的历史接口使用。旧版核心仍按全局地址查询，回退前应先暂停受影响商城的老带新入口，保留新增配置表以便恢复。

请求与响应字段见[商城用户资格查询契约](../groupbuy-core/README.md#商城用户资格查询契约)。


## 商城人群标签

商城运营人员在「商城运营工作台 → 经营设置 → 人群标签」登记标签 ID 与名称，配置启用状态和店铺使用范围。管理接口沿用商城运营工作台会话。商城维护实际用户的标签归属。商城运营可在大促草稿选择多个标签，报名店铺继承。店铺日常活动同样可选择多个店铺可用标签。标签选择不设数量上限，默认满足任一标签，也可切换为满足全部标签。未选择标签时不限人群。活动生效后固定标签和匹配方式，人群资格在新增锁单时实时查询。

部署时应用 [OPS 标签目录迁移](db/migration/2026-12-23-2-mall-audience-tags.sql)、[核心活动标签迁移](../groupbuy-core/db/migration/2026-12-23-2-activity-audience-tag.sql)及[多标签匹配迁移](../groupbuy-core/db/migration/2026-12-23-3-activity-audience-match.sql)。随后应用 [OPS 规则存储迁移](db/migration/2026-12-23-3-mall-campaign-audience-size.sql)和[核心活动及发布快照迁移](../groupbuy-core/db/migration/2026-12-23-4-activity-audience-size.sql)。先升级所有核心实例和执行开场任务的 OPS 实例，再启用多标签活动配置。回滚前须停止多标签活动的新增开团和参团。商城可通过[人群标签开放接口](../groupbuy-core/README.md#商城查询已登记的人群标签)查询自己在团一团登记的标签。

## 老带新门槛

日常拼团的店铺管理人员和有大促发布权限的商城人员，在相应活动的创建或编辑表单中选用老带新后配置门槛。大促采用整场规则，各店铺报名共用。日常活动在现有允许编辑的状态下修改，大促发布后玩法和门槛继续锁定。商城用户资格查询地址和凭证仍由商城开发者统一维护。

日常拼团及商城大促创建、编辑与详情接口通过顶层字段传递门槛。

| 字段 | 默认值 | 最小值 | 含义 |
| --- | ---: | ---: | --- |
| `customerNewDays` | 7 | 1 | 用户注册时长须小于该天数。 |
| `customerMaxCompletedOrders` | 3 | 0 | 用户在本商城已完成的订单数可等于上限。 |

两项同时满足才算新客。活动生效后按本活动门槛判断开团资格。已开团保留当时的门槛；核心中已生效的历史活动缺少活动专属门槛时沿用旧商城规则。

已有库保留[原商城规则](db/migration/2026-12-22-4-mall-customer-rule.sql)和[组队快照](../groupbuy-core/db/migration/2026-12-22-1-team-customer-rule.sql)，继续执行[活动门槛迁移](../groupbuy-core/db/migration/2026-12-23-1-activity-customer-rule.sql)。新库使用根目录初始化脚本。先升级全部核心实例，再升级 OPS 与前端。若回退到不支持活动门槛的核心版本，先暂停受影响活动的新开团，保留活动门槛和组队快照列。

## 商城免拼设置

商城运营人员从原商城单点登录进入「商城运营工作台 → 经营设置」，可以决定本商城是否开放免拼并设置机会获取门槛。默认关闭，默认每 2 笔结算完成订单获得一次机会；本商城的日常拼团和大促共用设置。

`GET /workspace/api/v1/mall/skip-group-threshold` 查询设置。同路径的 PUT 接收 `{"enabled":true,"requiredOrders":3}` 并返回保存结果。响应中的 `enabled` 表示商城保存的开关，`requiredOrders` 为 1–2147483647 的 JSON 整数。两项操作均实时核验商城运营授权，从会话确定商城。

修改门槛后，拼团核心按当前门槛计算可用机会。普通团的团长付款后，若团内只有自己的有效订单，可在有效期内消耗一次机会按原订单价格成团。关闭开关后立即停止接受新申请。整单退款成功后扣回订单贡献，已消耗的机会不退还。

新库使用根目录初始化脚本。已有库在更新拼团核心及运营服务前应用[商城免拼设置建表脚本](db/migration/2026-12-22-5-mall-skip-group-rule.sql)，无需回填配置。若回滚应用版本，保留配置表可供再次上线使用。

## 商城玩法与优惠方式

商城运营在「经营设置」按项启停普通、阶梯、老带新及直减、满减、折扣、满折、N 元购。常规玩法默认开放，由商城自行管理。优惠方式默认开放。免拼沿用独立开关。

`GET /workspace/api/v1/mall/activity-policy` 读取配置，同路径的 PUT 接收 `enabledPlayTypes` 和 `enabledDiscountStrategies` 两个数组，允许传空数组。店铺管理人员通过 `GET /workspace/api/v1/shop/daily-activities/activity-policy` 查询当前有效范围。优惠方式限制日常活动的辅助算价选项，团员及团长最终手填价格继续执行原校验。

新建、修改、发布大促和提交、批准新报价时，玩法与优惠方式均须符合商城当前配置；店铺报价还须满足本场大促规则。商城配置变更后，已经发布的活动、已批准的报价及在途订单继续按原规则执行。

新库使用根目录初始化脚本，已有库在升级前执行[商城玩法与优惠方式建表脚本](db/migration/2026-12-23-1-mall-activity-policy.sql)。旧平台授权记录保留用于历史追溯，商城经营规则从商城设置中读取。

## 商城外部接口的 Bearer 设置

开放平台开发者在「我的商城 → 商城接入」维护接口配置，内部开发者在「体系内商城 → 接入配置 → 商城服务接口」维护本人负责的商城。店铺授权核验、店铺资料服务、SKU 搜索、SKU 复核和用户资格查询分别配置 HTTPS 地址、Bearer 开关与凭证。交易通知采用 HTTPS 或 MQ 时，商城服务接口均可独立配置。全局关闭时按各接口配置发送请求头。全局开启时所有已配置的接口均须有各自的凭证，新配置地址时也须填写。请求发往部署已允许的 HTTPS 地址，由商城执行鉴权。

内部接口统一在 `/ops/api/v1/config/malls/{mallId}` 下使用 GET 查询、PUT 保存，请求携带内部会话和 `X-Ops-Platform: INTERNAL`。查询需 `config:mall:list`，写入需 `config:mall:update`，内部开发者的请求还校验本人负责的商城。各路径沿用开放平台对应的字段。

| 路径后缀 | 接口配置 |
| --- | --- |
| `/shop-authorization` | 店铺授权核验的 `verificationUrl`、`bearerEnabled` 和 `credential` |
| `/shop-directory` | 店铺资料服务的 `directoryUrl`、`bearerEnabled` 和 `credential` |
| `/sku-service` | SKU 搜索和复核的 `searchUrl`、`verifyUrl`，以及各自的 Bearer 开关和凭证 |
| `/customer-profile-service` | 用户资格查询的 `profileUrl`、`bearerEnabled` 和 `credential` |
| `/bearer-policy` | 全局 `globalEnabled` |

- 同一地址留空时沿用已保存的凭证。有效开关关闭时可以先保存地址，也可以预先填写凭证。更换地址时旧凭证清除，开启 Bearer 的接口须填写新凭证。
- `GET /merchant/api/v1/developer-malls/{mallId}/bearer-policy` 读取 `data.globalEnabled`。同一路径的 PUT 接收 `{"globalEnabled":true}`。缺少任何已配置接口的凭证时返回 HTTP 400，并指出对应接口。各接口读取只返回凭证是否已配置。
- 存量数据库先备份商城配置并暂停接入配置写入，执行[商城 Bearer 配置迁移](db/migration/2026-12-23-4-mall-bearer-policy.sql)，再升级核心和 OPS，最后上线前端并恢复配置写入。旧接口默认开启，原 SKU 共用凭证在迁移后可由搜索和复核分别沿用。新配置默认关闭。
- DDL 分步提交。迁移失败时先核对已新增的表和列，再补齐余下语句。启用新功能前可保留新增结构并回退应用版本。启用后如需回退，先暂停受影响接口，结合备份恢复旧版可读的地址和凭证，或者在商城协调配置旧版支持的单一 SKU 凭证后再切换。回退前核对不会恢复已作废的凭证。

### SDK 标准配置

已有库先执行 [服务配置版本迁移](db/migration/2026-12-26-1-sdk-service-config-revision.sql)，再升级全部 OPS 实例，最后发布开发者中心。新库使用根目录的初始化脚本。旧应用回滚时保留版本列，先隐藏向导，避免旧实例写入后新页面无法检测变更。

仅外部商城负责人和拥有 `CONFIGURATION` 的成员能调用 `/merchant/api/v1/developer-malls/{mallId}/sdk-configuration`。GET 返回脱敏快照和十进制字符串 revision。POST 子路径 `/preview` 仅核对当前 OPS 实例的目标允许列表和凭证规则，禁止提交凭证。PUT 基础路径按预览的 revision 与草案重新检查，另传 credentials 对象，键集合必须与 REPLACE 一致。scope、会话和权限由服务端确定。字段及样例见[技术设计第 7 节](../docs/superpowers/specs/2026-12-26-groupbuy-java-sdk-design.md)。

旧页面返回 E2005 时先刷新。保存超时先重读，勿自动重交。批量写入、全局认证和版本递增处于同一事务，五种原有单项编辑也会推进版本。未选择用户资格时保留既有配置。回调 URL 仅用于 SDK 开团时绑定。允许列表、加密配置和目标服务的实际可用性需要在隔离环境分别核对。

## 外部商城联调和日志

联调、日志和测试地址登记分别需要 INTEGRATION、LOGS、CONFIGURATION。负责人拥有本商城全部权限。以当前会话的商城成员关系为准。只在 OPS 侧显示测试输入的字段说明和返回摘要，不记录凭证、用户资料或原始请求。五项查询采用已登记的接口。模拟交易请求只接受列举的场景，不接受回调地址、正文或订单号。

升级前先执行 [Core 共享库增量](../groupbuy-core/db/migration/2026-12-26-2-developer-tools.sql)，升级 Core 后再发布 OPS。配置 `GROUPBUY_DEVELOPER_LOG_DAYS` 与 Core 保持一致。接口清单、地址允许列表、版本失效与回滚方式见[联调与追踪说明](../docs/developer-tools.md)。
