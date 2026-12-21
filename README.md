# 团一团开放平台

商城负责下单和支付，拼团核心负责试算、组队、锁单、结算、退单及通知。平台运营、平台开发人员和商城开发者从团一团开放平台登录，按服务端授予的权限使用系统。店员从商城后台授权进入团一团的单店工作区，查询本店的拼团业务。

| 应用 | 职责 | 本地入口 |
| --- | --- | --- |
| `groupbuy-core` | 正式商城登记、活动、交易和通知 | dev 默认端口 `8091` |
| `groupbuy-ops` | 平台账号、认证、申请及运营审核开通 | 默认端口 `8092` |
| `groupbuy-ops-web` | 开放平台登录、邮箱注册、商城入驻、运营及店铺工作区 | Vite 启动后打印的地址 |

## 构建和启动

使用 JDK 17、Maven 和 Node.js 22.12 或以上版本。

```bash
mvn clean verify
npm --prefix groupbuy-ops-web ci
npm --prefix groupbuy-ops-web run build
```

首次部署使用 [MySQL 8 初始化脚本](db/init.sql)。已有数据库按照 [开放平台后端说明](groupbuy-ops/README.md) 应用尚未执行的迁移，再核对账号、邮箱绑定、申请归属及在途开通记录。

按[拼团服务配置](groupbuy-core/README.md#快速开始)和[开放平台后端配置](groupbuy-ops/README.md)准备数据源、Redis、运营退出任务加密密钥、核心管理凭证及邮箱发信。然后启动核心和开放平台，再启动前端。

```bash
java -jar groupbuy-core/groupbuy-core-app/target/groupbuy-core-app.jar
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
npm --prefix groupbuy-ops-web run dev
```

前端开发代理默认指向 `http://127.0.0.1:8092`，使用 `GROUPBUY_OPS_API_TARGET` 覆盖。生产站点在同源代理上开放 `/platform/api/**`、`/ops/api/**`、`/merchant/api/**`、`/workspace/api/**`，部署 [前端构建产物](groupbuy-ops-web/README.md)。切流兼容路由 `/internal/merchant/**` 保留在受控网络。

## 登录及商城入驻

平台登录页提供「账号密码」与「邮箱验证码」两种登录方式。商城开发者使用邮箱注册并设置密码，平台生成全局唯一的 8 位纯数字用户名。账号提交成功后，页面和注册成功通知邮件展示用户名。一个已验证邮箱只能绑定一个登录账号。

开发者在「商城入驻」提交和跟踪申请。平台审核通过后自动登记商城、分配 `mallId` 并建立首任负责人关系。负责人可以在「我的商城」领取交易密钥、邀请成员和交接负责人。商城持编号和密钥调用正式拼团接口，开团锁单时提交整团结果回调地址。

升级前核实原商家账号库、Redis 剩余会话、邮件发信服务和旧站点转发。统一站点可接管旧商家页面，回滚窗口仍可恢复旧页面及独立后端发布版本。 [合并迁移与回滚方案](docs/superpowers/plans/2026-12-09-merge-merchant-into-ops.md)

## 商铺单店工作区

1. 有接入配置权限的商城开发者在「我的商城」配置授权核验地址和服务凭证。商城维护店员登录、单店权限和店铺拼团资格。
2. 店员在商城后台点击「拼团管理」。商城服务端通过 `POST /open/v1/group-buy/shop-sso/launches` 取得一次性跳转地址，再在新标签页打开。首次成功进入时，团一团关联商城店铺编号并分配 `merchantId`。
3. 每个标签页使用单店会话。团一团在读取业务数据前实时核验商城授权。店员可从本店活动查到组队结果和商城单号。店铺暂停拼团资格后，已关联店铺可供仍获授权的员工重新进入并只读查看。

跳转凭证有效期为 60 秒，店铺会话空闲 30 分钟后过期。工作区提供活动查询、日常拼团选品配置、排期发布和提前结束。接口参数、响应与失败处理见 [商铺单点登录与授权核验协议](docs/shop-sso-authorization-protocol.md)。

新库使用 [初始化脚本](db/init.sql)，已有库执行[店铺关联迁移](groupbuy-ops/db/migration/2026-12-21-1-shop-sso-association.sql)、[授权核验配置迁移](groupbuy-ops/db/migration/2026-12-21-2-shop-authorization-configuration.sql)及[核心活动查询索引迁移](groupbuy-core/db/migration/2026-12-21-1-shop-workspace-query.sql)。部署参数见 [开放平台后端说明](groupbuy-ops/README.md#商铺单店工作区)。

## 店铺自建日常拼团

商家在本店工作区新建活动，选一个商城 SKU，按玩法保存最终团员价和可选团长价。商城商品服务负责 SKU 搜索、复核及店铺资格；团一团使用保存的价格排期生效。店铺暂停资格期间未开场的活动不能生效，错过原定开场后需重新排期。

接入见[商城 SKU 服务协议](docs/mall-sku-service-contract.md)和[日常拼团规则](docs/shop-daily-groupbuy-design.md)。已有库执行核心[日常拼团生效迁移](groupbuy-core/db/migration/2026-12-21-2-shop-daily-publication.sql)、OPS [SKU 服务配置迁移](groupbuy-ops/db/migration/2026-12-21-3-mall-sku-service.sql)和[日常排期迁移](groupbuy-ops/db/migration/2026-12-21-4-shop-daily-activities.sql)。完成迁移和商城联调后开启 `GROUPBUY_SHOP_DAILY_SCHEDULER_ENABLED=true`，OPS 即开始扫描已到开场时间和待确认结束的活动。配置 `GROUPBUY_SHOP_SKU_ALLOWED_URLS` 和 `GROUPBUY_SHOP_SKU_ENCRYPTION_KEY` 后，由有权限的商城开发者在「我的商城」登记地址与服务凭证。

## 新版工作区报名商城大促

1. 店员从商城后台进入本店「拼团管理」，在「商城大促 → 可报名大促」逐 SKU 选品和提交方案，在「我的报名」查看进度。查看档和暂停资格的店铺可只读查询。
2. 商城在原大促审核页处理首次报名和复审。复审期间保留原批准方案，通过后才替换。已发布日常拼团和已批准大促共用同店、同 SKU 的排期约束。
3. 开场前通过商城商品服务复核归属、可售状态和店铺资格，按批准价生效。临时复核失败时在活动结束前重试。下架停止新增开团、参团，已有订单继续按既有规则处理。

规则、接口与验收见[新版大促报名](docs/shop-campaign-enrollment.md)。已有库先执行[新版大促报名迁移](groupbuy-ops/db/migration/2026-12-21-7-shop-campaign-enrollment.sql)，再部署核心、OPS 和前端。商城商品服务联调完成后开启 `GROUPBUY_SHOP_CAMPAIGN_SCHEDULER_ENABLED=true`，启用开场复核与下架重试。

## 运营工作台

| 工作台 | 入口 | 主要用途 |
| --- | --- | --- |
| 团一团运营 | 平台登录后进入「运营工作台」 | 按等待时间连续滚动查看待审核申请，进入原申请页处理。待确认登记仅在有异常时显示。 |
| 商城运营 | 商城后台「拼团运营」，由商城申请 `MALL_OPERATIONS` 范围的跳转 | 默认打开本商城已发布的日常拼团，也可查大促、已关联店铺、组队和拼团订单。 |
| 商家运营 | 商城后台具体店铺的「拼团管理」 | 查看本店待处理、即将开场和在售活动，进入本店组队和订单。管理档在店铺资格有效时可继续编辑日常拼团。 |

订单列表默认按锁单时间查询最近 7 天，按完整商城单号精确查单时不限日期。商城级与单店会话分别核验。商城负责提供运营权限核验及已关联店铺的批量资料查询。

已有库先执行[核心工作台查询索引](groupbuy-core/db/migration/2026-12-21-3-operations-workbench-queries.sql)、[商城店铺目录配置](groupbuy-ops/db/migration/2026-12-21-5-mall-shop-directory-configuration.sql)和[OPS 工作台迁移](groupbuy-ops/db/migration/2026-12-21-6-operations-workbenches.sql)，再升级核心、OPS 和前端。部署参数及数据范围见[三个运营工作台](docs/operations-workbenches.md)。

## 历史商铺申请接口

商城服务端使用核心已开通的商城 Bearer 凭证访问商铺申请开放接口
`/open/v1/group-buy/shop-onboarding/applications`。同一申请使用原 `Idempotency-Key` 重试。审核由团一团运营在开放平台办理。申请及账户以可信商城和商城侧店铺编号隔离。

已有库按编号执行 `groupbuy-ops/db/migration/2026-12-10-*.sql`，依次部署运营服务、核心服务和开放平台前端。新库执行 `db/init.sql`。关停第三批开放入口时撤下核心的入驻内网地址或更换独立中转凭证。历史商铺账号、申请和通知任务留作对账，回滚应用时保留增量表。

| 配置 | 作用 |
| --- | --- |
| `GROUPBUY_SHOP_OPS_BASE_URL` | 核心到运营的内网基址。 |
| `GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN` | 核心和运营两端一致的独立中转凭证，至少 32 个可打印非空格 ASCII 字符。 |
| `GROUPBUY_CORE_BASE_URL`、`GROUPBUY_CORE_ADMIN_TOKEN` | 运营通过核心管理接口查询商城启用状态和已登记回调地址，沿用已有配置。 |
| `GROUPBUY_MERCHANT_ENABLED` | 启用已有邮箱验证码、商家会话和邮件能力，沿用同一组工作环境配置。 |
| `GROUPBUY_SHOP_NOTIFICATION_ENABLED` | 启用运营通知扫描，默认关闭；完成迁移及邮件、回调配置后启用。 |
| `GROUPBUY_SHOP_PLATFORM_LOGIN_URL` | 开户邮件中的开放平台登录地址，可使用 `/login?redirect=%2Fshops` 跳转到商铺列表。 |
| `GROUPBUY_SHOP_CALLBACK_ALLOWED_URLS` | 部署侧批准的完整 HTTPS 回调地址，逗号分隔，与核心登记地址精确匹配。 |
| `GROUPBUY_SHOP_CALLBACK_SIGNING_KEY`、`GROUPBUY_SHOP_CALLBACK_KEY_ID` | 通知签名使用的 PKCS#8 Ed25519 私钥 Base64 和密钥编号，私钥通过部署环境注入。 |

商城实现 `SHOP_ONBOARDING_REVIEWED` 回调，使用平台公钥验证 `X-Tuan-Timestamp`、一个点和请求原始 JSON 字节拼接后的 Ed25519 签名。`X-Tuan-Signature` 为 Base64，密钥由 `X-Tuan-Key-Id` 选择。商城按 `eventId` 去重，持久化成功后返回 HTTP 2xx 与响应体 `success`。同一审核事件重试沿用 `eventId`，接收侧同时比较申请版本防止旧事件覆盖更新的进度。

[第三批开发方案](docs/superpowers/plans/2026-12-09-shop-onboarding-phase-three.md)
