# groupbuy-core 拼团核心服务

面向电商商城的**拼团营销中台**。商城负责商品、下单与支付。本服务负责拼团价格试算、组队、锁单、结算、退单、邀请返利，并通过 HTTPS 或 MQ 通知商城成团、超时和余单关单结果。

## 功能概览

| 能力 | 说明 |
|---|---|
| 商品页试算 | 按活动配置计算原价、优惠金额、拼团商品价，支持直减 / 满减 / 折扣 / 满折扣 / N 元购 5 种优惠，支持人群标签限定 |
| 拼团组队 | 支持普通拼团和自选档位团，Redis 按组队目标人数抢占名额，团长额外 95 折 |
| [老带新拼团](#老带新拼团) | 按商城配置的注册时长和已完成订单数区分新老客，老客开团、新客参团 |
| [完成订单赚免拼](#完成订单赚免拼) | 同一商城内默认每累计 2 笔结算完成订单获得一次机会，符合条件的普通团可在支付后使用 |
| [活动运营管理](#运营管理接口) | 提供选品、草稿维护、价格预览、发布和下架接口 |
| 锁单 | 用户下单时占用组队名额，同一外部交易单号幂等 |
| 结算 | 商城支付成功后结算，凑满人数即拼团完成并触发回调 |
| 退单 | 区分「未成团未支付 / 未成团已支付 / 已成团已支付」三种场景，未成团团长退单时，有有效团员则转让团长，无有效团员则结束组队并使邀请码失效 |
| 超时处理 | 定时扫描超时未成团的组队自动退单，同时失效对应邀请码 |
| 邀请返利 | 为组队生成唯一邀请码，被邀请人凭码参团，成团回调中携带邀请人列表 |
| 回调通知 | HTTP 或 RabbitMQ 两种方式，回调任务落库，失败定时补偿，最多重试 5 次 |
| 动态配置 | 降级开关、按用户切量、来源渠道黑名单，通过 Redis 发布订阅实时生效，无需重启 |

## 商城接入流程

1. 中台运营登记商城，为商城服务端签发独立凭证。商城按归属配置交易通知目标。
2. 商城按店铺选择商品并发布普通单档拼团活动。商品和活动按商城及店铺隔离。
3. 商城调用试算和锁单接口，以锁定的拼团商品价计算整单应付。商城核对渠道支付成功且实收与订单应收一致后调用结算接口。
4. 商城幂等处理成团、超时和关单通知，根据原订单和原支付记录办理退款。

接入前按顺序执行数据库迁移。使用 HTTPS 通知的商城需配置[独立的回调签名密钥](#回调签名密钥管理)。请求和响应示例见[商城接入与商家活动管理](#商城接入与商家活动管理)和[商城交易回调](#商城交易回调)。

## 技术栈

| 类别 | 选型 |
|---|---|
| 语言 / 框架 | Java 17、Spring Boot 2.7.12 |
| 持久层 | MyBatis 2.1.4、MySQL 8 |
| 缓存 / 分布式锁 | Redis（Redisson 3.26.0） |
| 消息队列 | RabbitMQ（spring-boot-starter-amqp） |
| 其他 | OkHttp（HTTP 回调）、Guava、Fastjson2、Lombok |

## 工程结构

项目按 DDD 分层拆为 7 个 Maven 模块。

```
groupbuy-core
├── groupbuy-core-api             对外接口定义、请求 / 响应 DTO
├── groupbuy-core-app             启动类、配置类、MyBatis 映射文件、测试
├── groupbuy-core-case            商品页、锁单、订单查询、退单和超时处理的用例编排
├── groupbuy-core-domain          领域层：activity（试算）/ tag（人群标签）/ trade（交易）
├── groupbuy-core-infrastructure  仓储实现、DAO、Redis / MQ / HTTP 适配、动态配置
├── groupbuy-core-trigger         入口层：HTTP 接口、定时任务、MQ 监听
└── groupbuy-core-types           通用组件：规则树、责任链、注解、枚举、异常
```

### 流程编排

Trigger 负责 HTTP 参数校验和 DTO 转换、消息解析及定时触发。有多个业务步骤的入口调用 Case，由 Case 按用例组织领域能力。结算、邀请码、DCC 等已由单个领域服务完成的入口可以直接调用 Domain。价格、资格和状态流转由 Domain 决定，多表写入的事务由仓储实现管理。

`types` 模块提供两套通用框架，业务流程在其上组装：

- **规则树**（`design/framework/tree`）：支持多线程预加载数据
  - 试算：根节点 → 开关节点（降级 / 切量）→ 标签节点（人群标签）→ 营销节点（优惠计算）→ 尾节点
  - 退单：根节点 → 重复退单校验 → 退单执行（按订单和组队状态选择策略）→ 尾节点
- **责任链**（`design/framework/link`）
  - 锁单：活动校验 → 邀请码 → 组队校验 → 用户参与资格 → 老带新资格 → 组队名额抢占
  - 结算：来源渠道黑名单 → 订单状态 → 支付时间
  - 邀请：邀请人资格 → 组队状态

### 拼团生命周期

```mermaid
sequenceDiagram
    participant M as 商城
    participant G as 拼团服务
    participant R as Redis
    participant DB as MySQL

    M->>G: /index/calc 商品页试算
    G-->>M: 拼团价 + 可参与组队
    M->>G: /trade/lock_order 锁单
    G->>R: 抢占组队名额
    G->>DB: 新建组队 / 更新锁单量，写入订单
    G-->>M: 订单号、拼团商品价
    Note over M: 用户付款，商城核对应收与实收
    M->>G: /trade/settle_order 结算
    G->>DB: 更新订单与组队进度，满员则写入回调任务
    G-->>M: 是否成团
    G-)M: 拼团完成回调（HTTP / MQ，失败定时补偿）
```

## 快速开始

以下核心服务构建和启动命令在 `groupbuy-core/` 目录执行。

### 1. 环境要求

| 依赖 | 版本 / 说明 |
|---|---|
| JDK | **17**。项目使用的 Lombok 1.18.26 不兼容 JDK 21，在 JDK 21 下编译会报 `NoSuchFieldError: JCTree$JCImport` |
| Maven | 3.6+ |
| MySQL | 8.x，库名 `groupbuy-market-plus` |
| Redis | 用于名额抢占、分布式锁、动态配置 |
| RabbitMQ | 用于 MQ 回调与退单消息 |

### 2. 数据库

首次部署按仓库根目录的[数据库初始化步骤](../README.md#初始化数据库)建库。核心服务和运营服务共用 `groupbuy-market-plus`。商品、优惠、人群标签及活动数据按业务需要配置。

已有数据库按以下顺序执行尚未应用的核心迁移，提前核对各迁移要求的表和索引。

1. [自选档位](db/migration/2026-11-18-tiered-group-buy.sql)
2. [活动运营管理](db/migration/2026-11-18-2-activity-admin.sql)
3. [免拼账本](db/migration/2026-11-18-3-earned-skip-group.sql)
4. [老带新活动与组队开关](db/migration/2026-11-18-4-old-brings-new.sql)
5. [商城接入](db/migration/2026-12-04-1-mall-access.sql)
6. [商品活动归属](db/migration/2026-12-04-2-mall-activity-scope.sql)
7. [交易归属](db/migration/2026-12-04-3-mall-trade-scope.sql)
8. [商城通知](db/migration/2026-12-04-4-mall-trade-notifications.sql)
9. [商城直接登记与入驻联调地址分开](db/migration/2026-12-14-1-mall-registration.sql)
10. [商城团结果通知](db/migration/2026-12-14-2-team-result-notify.sql)
11. [商铺工作区活动查询索引](db/migration/2026-12-21-1-shop-workspace-query.sql)
12. [商铺日常拼团核心生效](db/migration/2026-12-21-2-shop-daily-publication.sql)
13. [运营工作台交易查询索引](db/migration/2026-12-21-3-operations-workbench-queries.sql)
14. [老带新组队门槛快照](db/migration/2026-12-22-1-team-customer-rule.sql)
15. [商城 MQ 组队和通知目标](db/migration/2026-12-23-8-mall-team-notify-mq.sql)
16. [开放平台与内部平台商城归属和投递方式](db/migration/2026-12-24-mall-platform-notify.sql)
17. [内部商城首任开发者](db/migration/2026-12-24-mall-platform-owner.sql)
18. [付款后免拼与结算状态](db/migration/2026-12-25-post-payment-skip-group.sql)
19. [邀请码邀请人编号](db/migration/2026-12-25-invite-user-id-collation.sql)，先完成[订单用户编号迁移](db/migration/2026-12-23-6-order-user-id-collation.sql)
20. [开放平台回调签名密钥与操作记录](db/migration/2026-12-26-1-webhook-key.sql)，在商城平台归属迁移后执行。

启动新版核心服务前，共享库还需应用[历史商城老带新门槛迁移](../groupbuy-ops/db/migration/2026-12-22-4-mall-customer-rule.sql)和[活动老带新门槛迁移](db/migration/2026-12-23-1-activity-customer-rule.sql)。

MySQL DDL 分步提交。迁移中断时先核对已创建的表、字段和索引，再补齐剩余语句，必要时从备份恢复。

涉及的数据表：

| 表 | 用途 |
|---|---|
| `activity` | 拼团活动配置（目标人数、有效时长、参与次数上限、人群标签等） |
| `discount` | 优惠配置（优惠类型、营销计划 ZJ/MJ/ZK/MZK/N、计算表达式、人群标签） |
| `sku` | 商品信息 |
| `sc_sku_activity` | 来源、渠道、商品与活动的关联，及该映射的可选拼团档位 |
| `crowd_tags` / `crowd_tags_user` / `crowd_tags_job` | 人群标签、标签用户、标签任务 |
| `group_buy_team` | 拼团组队（含开团档位、人数、价格、状态、有效期、老带新门槛快照及回调配置） |
| `group_buy_team_order` | 拼团订单（外部交易单号、价格、状态、邀请人） |
| `notify_task` | 拼团与商城回调任务，`task_id` 具有唯一索引 |
| `invite` | 邀请码 |
| `group_buy_activity_admin` | 活动草稿、发布与下架状态 |
| `group_buy_skip_account` / `group_buy_skip_record` | 免拼机会余额与订单账本 |
| `group_buy_mall` | 接入商城归属、凭证摘要、入驻联调地址和新团通知配置 |

#### 自选档位配置

先在目标库执行迁移脚本，确认两列已添加、现有记录的新列为空，再部署应用。所有实例升级后，从现有普通团活动配置出发，设置对应商品、来源和渠道的档位。保留原活动与普通优惠配置，商品页的 `goods.payPrice` 继续返回原试算口径，选档下单使用 `tiers` 给出的报价。

```sql
UPDATE sc_sku_activity
SET tiers_json = '[
  {"tierId": 1, "targetCount": 3, "memberPrice": 79.00},
  {"tierId": 2, "targetCount": 5, "memberPrice": 69.00}
]'
WHERE activity_id = 100123 AND goods_id = '9890001'
  AND source = 's01' AND channel = 'c01';
```

上述 ID 为示例，执行前先核对目标行和商品原价。档位 ID 为正整数，同一配置内唯一。成团人数至少为 2，按人数升序展示，人数越多价格越低。团员价以元计，最多精确到分，在 0.01 元与商品原价之间。团长价为团员价的 95%，四舍五入到分，最低 0.01 元。

需要停止开放新档位时，将对应映射的 `tiers_json` 设为 `NULL`。现有档位团仍按开团时保存的人数和价格继续交易。回滚旧版应用前，应先关闭档位并等待在途档位团处理完成。迁移的两列允许为空，可以保留以备再次部署。

### 3. 配置

编辑 `groupbuy-core-app/src/main/resources/application-dev.yml`，填写以下连接信息（默认留空）：

```yaml
spring:
  datasource:
    username: <数据库用户名>
    password: <数据库密码>
    url: jdbc:mysql://localhost:3306/groupbuy-market-plus?...
  rabbitmq:
    addresses: <RabbitMQ 地址>
    port: <端口>
    username: <用户名>
    password: <密码>

redis:
  sdk:
    config:
      host: <Redis 地址>
      port: <端口>
```

默认激活 `dev` 环境，服务端口 `8091`。

### 4. 编译与启动

```bash
# 编译打包
mvn clean package -DskipTests

# 启动
java -jar groupbuy-core-app/target/groupbuy-core-app.jar
```

也可以在 IDE 中直接运行 `groupbuy-core-app` 模块的 `groupbuy.market.plus.Application`。

## 接口说明

所有接口统一返回格式：

```json
{ "code": "0000", "info": "成功", "data": { } }
```

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/index/calc` | 商品页试算：价格、可参与组队、统计信息 |
| POST | `/trade/lock_order` | 锁单 |
| POST | `/trade/settle_order` | 结算 |
| POST | `/trade/refund_order` | 退单 |
| POST | `/trade/refund_result` | 回传全额退款成功结果或历史退款请求结果 |
| POST | `/trade/skip_group` | 对已付款的原团使用免拼机会 |
| GET | `/trade/skip_group/balance?userId=...` | 查询本商城用户的免拼机会及累计进度 |
| GET | `/trade/orders/{outTradeNo}?merchantId=...` | 补查订单、组队及退款状态 |
| POST | `/trade/team_progress/{teamId}` | 查询组队进度 |
| POST | `/trade/invite` | 生成邀请码 |
| POST | `/dcc/config/update?key=&value=` | 推送动态配置 |

### 商城接入与商家活动管理

中台运营使用 `GROUPBUY_ADMIN_TOKEN` 管理商城接入。商城服务端持独立凭证调用开放接口，确认当前登录人有权操作 `merchantId` 指定的店铺。`merchantId` 直接填写商城维护的店铺编号，与单点登录的 `externalShopId` 相同。中台从凭证确定 `mallId`，商品、活动和交易按 `mallId + merchantId` 归属保存。不同商城可以使用相同的店铺编号，两个店铺或商城也可以使用相同的外部商品号。

| 方法 | 运营路径 | 用途 |
|---|---|---|
| GET | `/admin/group-buy/malls` | 按平台范围、`afterMallId`、`limit` 查询商城 |
| GET | `/admin/group-buy/malls/{mallId}` | 按平台和可选负责人范围查询单个商城及其交易通知配置 |
| POST | `/admin/group-buy/malls` | 登记商城并签发凭证，传 `mallId` 和 `name`，内部商城还须传 `ownerAccountId` |
| PUT | `/admin/group-buy/malls/onboarding/{onboardingId}` | 开通入驻申请，新申请省略 `mallId` 或传 `null`，已有编号的申请沿用原值 |
| PUT | `/admin/group-buy/malls/{mallId}` | 修改 `name`、`enabled` |
| PUT | `/admin/group-buy/malls/{mallId}/profile` | 修改 `name` 及提交的新团投递配置 |
| PUT | `/admin/group-buy/malls/{mallId}/notification` | 独立保存内部商城面向新团的交易通知方式 |
| PUT | `/admin/group-buy/malls/{mallId}/enabled` | 仅修改接入状态 `enabled` |
| POST | `/admin/group-buy/malls/{mallId}/rotate-credential` | 轮换凭证，旧凭证随即失效 |
| GET | `/admin/group-buy/malls/{mallId}/notify-tasks` | 分页查询通知及退款状态 |
| POST | `/admin/group-buy/malls/{mallId}/notify-tasks/{eventId}/retry` | 将终态失败通知放回待投递队列 |

运营服务按已校验的登录平台发送 `X-Ops-Mall-Scope`，值为 `EXTERNAL` 或 `INTERNAL`，省略时使用开放平台。新商城归属由已鉴权的管理入口确定。开放平台申请和商城交易通知使用 HTTPS。内部商城首次登记须传已核验的内部开发者运营账号 ID `ownerAccountId`，交易通知留待登记后配置。通过 `/notification` 选择 `notifyType: "HTTP"` 时传 `callbackUrl`，选择 `notifyType: "MQ"` 时由服务生成交换机和商城路由绑定。列表返回商城 `scope`、`ownerAccountId` 及交易通知配置。OPS 可按已登录的开发者账号传可选查询参数 `ownerAccountId` 限制内部商城管理操作。详情中的 `callbackUrl` 是历史入驻联调地址，`tradeCallbackUrl` 是交易通知地址，两者保存和生效的场景各自独立。

新入驻商城的 `mallId` 为随机 10 位数字字符串，首位为 1–9。同一 `onboardingId` 重试沿用已登记的编号，重试响应的 `token` 为空。首次登记或轮换签发的 `data.token` 为 32 个字符，采用无填充的 URL 安全 Base64 编码。已发放的 `gbm_` 格式凭证在轮换前仍可使用。请将签发的凭证存入商城服务端的凭证管理系统。商城通过 `Authorization: Bearer <token>` 调用开放接口。凭证无效时返回 HTTP 401、业务码 `E0043`。商城停用后，已锁单订单可继续重放、查询、结算和退单。新增锁单在事务提交前校验启用状态，停用时返回 `E0056`。仅供商铺入驻审核使用的登记地址沿用独立的入驻接口，商城交易通知使用团上绑定的地址。

以下路径以 `/open/v1/group-buy/shop` 为前缀，使用查询参数 `merchantId` 传入商城店铺编号。例如，店铺 `青禾/一号店` 的商品列表通过 `GET /open/v1/group-buy/shop/products?merchantId=%E9%9D%92%E7%A6%BE%2F%E4%B8%80%E5%8F%B7%E5%BA%97` 查询。可直接放入 URI 路径段的店铺编号也可使用 `/open/v1/group-buy/merchants/{merchantId}` 作为前缀。

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/products` | 分页查看店铺在团一团已登记的商品目录 |
| GET | `/activities` | 分页查询商家活动 |
| GET | `/activities/{id}` | 查询商家活动详情 |
| POST | `/activities/preview` | 校验单档普通团参数 |
| POST | `/activities` | 创建活动草稿 |
| PUT | `/activities/{id}` | 更新活动草稿 |
| POST | `/activities/{id}/publish` | 发布活动 |
| POST | `/activities/{id}/offline` | 下架活动 |

独立商品同步写入口已下线。预览、创建、更新和首次发布通过运营服务复核该店铺的 SKU。活动使用商城的外部 `goodsId`，金额单位为元，活动起止时间使用带时区的 ISO 8601 字符串。成团人数支持 2 至 10000 人，团有效期默认 30 分钟，每位用户默认可参团 1 次。当前沿用原有团长价规则，预览同时返回团长价格。预览、创建和更新的请求示例如下。

```json
{
  "name": "三人拼团",
  "goodsId": "sku-01",
  "startTime": "2027-01-01T10:00:00+08:00",
  "endTime": "2027-01-08T10:00:00+08:00",
  "targetCount": 3,
  "memberPrice": 79.00,
  "validMinutes": 30,
  "userLimit": 1
}
```

核心通过 `GROUPBUY_SHOP_OPS_BASE_URL` 和 `GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN` 使用运营服务的[商城 SKU 复核配置](../docs/mall-sku-service-contract.md)。复核确认商品在所选店铺可售后才允许发布。商品不可售返回 `E0040`，复核暂不可用返回 `E0060`。首次发布保存已复核的单件原价，交易试算以活动快照计价。

已有库先暂停商品写入及活动发布，再执行[商城活动原价补齐](db/migration/2026-12-23-7-activity-original-price.sql)。迁移使用当前商品目录补齐早期活动缺失的原价快照。已有报价快照和已锁单的金额沿用原记录。依次升级运营服务和核心服务后恢复活动发布。

越权查询活动与活动不存在使用同一业务错误 `E0039`。重复发布返回原活动编号，重复下架返回成功。旧运营入口仍负责空归属历史活动。正式交易使用上方登记的商城凭证，从商城服务端调用。

部署前按顺序执行 [商城接入迁移](db/migration/2026-12-04-1-mall-access.sql)、[商品活动归属迁移](db/migration/2026-12-04-2-mall-activity-scope.sql)、[交易归属迁移](db/migration/2026-12-04-3-mall-trade-scope.sql) 和 [商城通知迁移](db/migration/2026-12-04-4-mall-trade-notifications.sql)。执行前核对已有活动运营迁移和目标库真实表结构。中台内部商品号使用 32 个 ASCII 字符，`sku.goods_id`、`sc_sku_activity.goods_id`、`group_buy_team.goods_id` 和 `group_buy_team_order.goods_id` 至少需要容纳 32 个字符。历史记录沿用迁移中的空归属默认值。全量更新应用实例后，在独立环境验证同商品号的跨商城发布，再开放入口。

```sql
SELECT table_name, column_name, column_type, character_maximum_length
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name IN ('sku', 'sc_sku_activity', 'group_buy_team', 'group_buy_team_order') AND column_name = 'goods_id')
       OR (table_name = 'sku' AND column_name = 'original_price')
       OR (table_name = 'group_buy_team_order' AND column_name = 'out_trade_no')
       OR (table_name = 'notify_task' AND column_name = 'task_id'));
```

若商品号不足 32 个字符，先按目标库的字段定义和索引约束扩列。原价字段需支持两位小数及接口允许的价格上限 999999.99 元。确认商城订单号列宽支持接口上限，组队和订单内部 ID 全局唯一。用 `SHOW INDEX FROM group_buy_team_order` 检查是否存在阻止两家商城使用同一外部单号的旧全局唯一索引，按已确认的目标库索引调整。通知任务号须容纳 `MALL_REFUND:` 加内部订单号。

新商城写入数据后，如需回退，先停止开放入口并保留数据库备份，优先切到仍具备归属过滤的兼容版本。切回迁移前的应用时，须先在备份中按归属隔离开放商城的数据，同时保留历史商城最新的订单与任务记录。

### 商铺工作区单点登录

商城服务端使用已有商城凭证调用 `POST /open/v1/group-buy/shop-sso/launches`，请求提供 `externalShopId`、`operatorId` 和 `mallSessionId`。核心从鉴权结果取得商城归属，通过 `GROUPBUY_SHOP_OPS_BASE_URL` 和 `GROUPBUY_SHOP_INTAKE_SERVICE_TOKEN` 转发给运营服务。签发成功返回 HTTP 201、跳转地址及 60 秒有效期。链路暂不可用返回 HTTP 503，商城可从同店入口重新发起。详见[商铺接入协议](../docs/shop-sso-authorization-protocol.md)。

运营服务在受控网络使用 `GROUPBUY_ADMIN_TOKEN` 读取 `/internal/ops/v1/shop-workspace/malls/{mallId}/activities` 及其活动、组队详情，在查询参数 `merchantId` 传入商城店铺编号。所有查询按商城和店铺隔离，分页从 1 开始，默认每页 20 条，最多 100 条。组队订单只返回商城单号和拼团侧状态。升级需执行工作区活动查询索引迁移。回滚旧版本应用时可以保留该索引。

### 商铺日常拼团生效

运营服务持核心管理凭证调用 `/internal/ops/v1/shop-daily/{dailyId}`。日常活动编号支持商城工作区生成的 UUID。`PUT` 提交 `mallId`、`merchantId`、已经商城复核的 `skuId`、商品名、活动名称、玩法、排期和最终价格。相同店铺和日常活动编号使用同一报价重试时，返回原核心活动编号。团一团按商家最后确认的原价快照和最终团员价、团长价执行，阶梯各档共用一个 SKU。历史活动沿用原团长价规则。

日常、大促固定价及大促策略价发布请求均可在各档 `tiers[]` 提交 `minimumRealPaidCount`。缺省或 `null` 表示关闭，启用时值至少为 2 且小于该档目标人数。例如 5 人档填写 3。免拼档省略此字段，无效门槛返回 `E0036`。档位配置随报价保存，发布编号重试时应提交同一报价。已有报价无该字段时按关闭处理。

`GET` 携带 `mallId` 和 `merchantId`，返回已生效过的核心活动编号，未生效返回 HTTP 404 和 `E0039`。提前结束使用 `POST /internal/ops/v1/shop-daily/{dailyId}/end`，请求体只传商城和店铺编号，关闭新增开团和参团，已有订单沿用支付补报规则。已结束的活动可重复结束，未生效过的活动返回 HTTP 404 并阻止晚到的生效请求。

创建排期或修改售卖时段前，可查询 `GET /internal/ops/v1/shop-daily/conflict`。参数为 `mallId`、`merchantId`、`skuId`、`startTime` 和 `endTime`，时间为 ISO 8601 时间点。响应 `data.conflict` 表示核心已有的同店同 SKU 可售活动是否和该时段相交，活动开场仍由事务校验。

部署前执行[商铺日常拼团核心生效迁移](db/migration/2026-12-21-2-shop-daily-publication.sql)。回滚前先停止新的日常活动生效并按业务需要结束现有日常活动，保留已生效记录、订单及报价快照。重新启用后仍可按原编号对账。

### 商城、商家运营工作台交易查询

运营服务使用已有的核心管理服务凭证调用 `/internal/ops/v1/operations/{mallId}` 下接口。运营服务先校验当前账号的商城或店铺归属，再从会话传入商城；单店会话同时固定传入 `merchantId`。查询中的活动和组队归属均按商城、店铺关联。响应只返回运营使用的拼团记录和金额。

| 接口 | 口径 |
| --- | --- |
| `GET /orders` | 以锁单时间倒序分页，默认最近 7 天。精确 `outTradeNo` 查单不限日期。单号在当前商城内唯一。订单状态与组队状态分别返回。 |
| `GET /teams` | 以开团时间倒序分页，默认最近 7 天。未提供日期时，精确 `teamId` 下钻不限日期。已超过售卖截止且仍未流转的团显示 `EXPIRED`。 |
| `POST /shop-counts` | 请求体为 JSON 字符串数组，例如 `["shop-1","shop-2"]`，最多 100 个店铺编号。返回各店此刻的在售活动数和仍在有效期内的拼团中组队数。 |

订单和组队都可按店铺、活动及状态筛选，时间传 ISO-8601，`from` 包含、`to` 排除。无结果返回空列表。商家和商城查询均使用相同的分页响应。

### 单店大促批准价生效

运营服务持核心管理凭证访问 `/internal/ops/v1/shop-campaign/{publicationId}`。发布 `PUT` 采用与日常拼团相同的报价结构，包含商城、店铺、SKU、审核时原价快照、最终档位价格及统一售卖窗口。大促单团有效期为 1 至 43200 分钟。审核后商城原价变化时，核心使用已保存的原价快照和最终团员价、团长价。每条报名保存独立发布编号。

| 请求 | 作用 |
| --- | --- |
| `GET /internal/ops/v1/shop-campaign/{publicationId}` | 请求携带 `mallId`、`merchantId`，查询已生效的核心活动编号。未知结果返回 HTTP 404 和 `E0039`。 |
| `POST /internal/ops/v1/shop-campaign/{publicationId}/end` | 请求体包含 `mallId`、`merchantId`，停止新增开团和参团。未生效的发布编号返回 HTTP 404，并保留关闭记录以阻止晚到的生效请求。 |
| `GET /internal/ops/v1/shop-campaign/conflict` | 使用与日常拼团相同的参数，检查同一店铺同一 SKU 的可售时段。 |

自然结束使用组队原截止时间和支付补报处理。提前结束沿用核心已有组队截止和补报规则。批准价大促复用商铺发布表，以内部 `campaign:` 前缀隔离日常活动的发布编号，并沿用原发布表迁移。

### 商城大促商品发布

以下接口供运营服务持核心运营凭证调用。`submissionId` 是商城大促的商品报名编号。预览和发布共用 `mallId`、`merchantId`、`goodsId`、`name`、`startTime`、`endTime`、`validMinutes`。时间带时区，单团有效期以分钟计。

新版请求传 `playType`（`ORDINARY`、`LADDER`、`OLD_BRINGS_NEW`、`SKIP_GROUP`）和 `tiers`。每档提供 `targetCount`、`strategy`、`value`，满减和满折扣同时传 `threshold`。金额以元计，折扣使用 0 到 1 之间的小数。旧版请求沿用 `targetCount` 和 `memberPrice`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/admin/group-buy/campaign-products/catalog` | 按商城、商铺及游标返回报名可选商品 |
| POST | `/admin/group-buy/campaign-products/{submissionId}/preview` | 校验商城状态、商品归属、拼团优惠和活动冲突 |
| PUT | `/admin/group-buy/campaign-products/{submissionId}` | 按发布时的商品原价复算并固定活动价格。相同报名编号及配置可重试 |
| POST | `/admin/group-buy/campaign-products/{submissionId}/offline` | 停止开团和参团，旧团进入支付补报。重复关闭成功，预先关闭能阻止晚到的发布请求 |

`E0036` 表示价格或团规则不合法，`E0040` 表示归属内没有对应商品，`E0042` 表示该商品已有时段冲突，`E0041` 表示无法按当前状态发布或更新，`E0043` 表示商城未启用或管理凭证校验未通过。使用已有库时，先核对[发布记录迁移](db/migration/2026-12-07-1-campaign-products.sql)，再执行[支付补报窗口迁移](db/migration/2026-12-14-3-payment-report-window.sql)和[商城大促发布迁移](db/migration/2026-12-14-4-campaign-publication.sql)。

商城通过开放接口创建、更新或发布普通拼团前，核心会检查当前商城的玩法权限。商城关闭普通拼团时返回 `E0057`。已发布的活动保留原执行规则。已有数据库需在核心升级前应用 [商城玩法与优惠方式建表脚本](../groupbuy-ops/db/migration/2026-12-23-1-mall-activity-policy.sql)。

### 商品页试算 `/index/calc`

商城交易请求统一在服务端发送 `Authorization: Bearer <商城凭证>`。商城校验商家和用户身份，将本商城的店铺编号作为 `merchantId` 传入。编号支持 1 至 128 个 Unicode 字符，首尾不含空白，值内不含控制字符。商城须保证编号稳定且不会复用。中台由凭证识别商城，使用登记商品的来源和渠道。

```json
{"merchantId":"merchant-a","userId":"user01","goodsId":"sku-01"}
```

响应中的 `activityId` 用于下单，`goods.goodsId` 为商城商品号，`tiers` 返回团员价、团长价和组队人数。有进行中的团时，`teamList` 返回可以展示的组队。下单时以锁单返回的拼团商品价为准。

### 锁单 `/trade/lock_order`

```json
{"merchantId":"merchant-a","userId":"user01","goodsId":"sku-01","activityId":100123,"outTradeNo":"mall-order-001","teamResultCallbackUrl":"https://mall.example.com/webhooks/groupbuy"}
```

开团时省略 `teamId` 和 `inviteId`。参团可传其一，同时传入时须指向同一组队。普通单档团开团可省略 `tierId`。锁单同步返回。

- **开放平台**：省略 `notifyConfig` 或传 `{"notifyType":1}`。开团可以按原协议提供 `teamResultCallbackUrl`。未传时，使用运营登记的交易通知地址，未登记则返回 `0002`。地址以 HTTPS 开头，包含主机且不得含用户信息、查询参数或片段，最长 2048 字符。
- **内部平台**：省略 `notifyConfig` 和 `teamResultCallbackUrl`，新团使用接入配置中选择的 HTTPS 或 MQ 目标。待配置的内部商城开新团返回 `0002`。仍发送 `notifyConfig` 时，其方式须与商城登记一致。MQ 请求省略 HTTPS 地址。HTTPS 请求如传入地址，须与登记值一致。
- **参团和重放**：参团省略 `notifyConfig`，结果沿用开团时保存的投递目标。同一单号的合法重放沿用已存的团和通知设置。

返回 `teamId`、`orderId`、`payPrice` 和 `payDeadline`。`payPrice` 是锁定的拼团商品价。`deductionPrice` 为原价与拼团商品价之差，包含团长优惠。商城以拼团商品价为基础，结合商城券和附加费用计算整单应付。商城订单号须为 1 至 64 个 ASCII 字符，以字母或数字开头，后续允许字母、数字、点、下划线和连字符。后续请求需保留原单号的大小写。同一商城内单号和下单意图一致时回放原锁单及当前状态，关键参数不同或同一商城的其他店铺已占用该单号返回 `E0051`。相同请求并发重试时，已提交则返回原团号，仍在处理且暂未查询到订单时可收到 `E0031`，商城应使用原请求重试。商城只为仍可支付的订单创建支付。归属外商品、团或邀请码按对应资源的不存在口径处理。

新组队的 `teamId` 使用 `TEAM` 前缀加雪花算法生成的十进制数字，最多 23 个字符。商城继续将其作为字符串保存和回传，历史团号和已有锁单继续使用原值。发号使用 UTC 毫秒时间、节点编号和同毫秒序列。为每个同时运行的 Core 实例配置不同的环境变量 `GROUPBUY_TEAM_ID_WORKER_ID`（0–1023），启动时读取。单实例 `dev` 默认使用 0，其他 profile 需显式配置。滚动发布时，并行运行且使用雪花发号的实例也需要分别配置节点编号。发现时钟回拨、同毫秒序列耗尽或组队编号冲突重试耗尽时，接口返回 `E0031`，商城按原单号重试。

### 运营管理接口

独立后台的**服务端**调用 `/admin/group-buy`，通过 HTTPS 或内部可信链路发送 `Authorization: Bearer <令牌>`。服务端部署时注入至少 32 个字符的 `GROUPBUY_ADMIN_TOKEN`。凭据由独立后台保管，操作员的登录、角色权限和审计由后台负责。缺少有效服务凭据时返回 HTTP 401、业务码 `E0043`。

| 方法 | 路径（相对于 `/admin/group-buy`） | 用途 |
|---|---|---|
| GET | `/products` | 选择现有商品，按商品主键分页 |
| GET | `/activities` | 查询后台活动列表 |
| GET | `/activities/{id}` | 查询配置及草稿、已发布或已下架状态 |
| POST | `/activities/preview` | 校验商品与档位并返回团员价、团长价 |
| POST | `/activities` | 保存一条草稿，返回草稿编号 |
| PUT | `/activities/{id}` | 更新草稿 |
| POST | `/activities/{id}/publish` | 发布，返回交易侧活动编号 |
| POST | `/activities/{id}/offline` | 下架 |

列表支持 `afterId` 和 `limit`，默认分别为 0 和 20，每次最多 100 条。下一页使用本页最后一条的 `id`。预览、创建和更新使用相同的请求体：

```json
{
  "name": "新品拼团",
  "goodsId": "9890001",
  "source": "s01",
  "channel": "c01",
  "startTime": "2026-11-20T10:00:00+08:00",
  "endTime": "2026-11-27T22:00:00+08:00",
  "validMinutes": 30,
  "userLimit": 1,
  "oldBringsNewEnabled": true,
  "tiers": [
    {"tierId": 1, "targetCount": 3, "memberPrice": 79.00},
    {"tierId": 2, "targetCount": 5, "memberPrice": 69.00}
  ]
}
```

发布后到开始时间自动开放开团，同一商品、来源和渠道只对应一个可开团活动。原活动下架或结束且没有可继续参团的组队时，商品才可切换到新活动。下架后商品页停止展示可开团档位，旧团按自身有效期继续参团、结算或退单。重复发布和重复下架返回已有结果。缺少活动或商品返回 `E0039` 或 `E0040`，状态变更冲突返回 `E0041`，商品映射占用或活动编号冲突返回 `E0042`。交易侧下架活动拒绝新开团返回 `E0038`。

启用前按顺序执行档位迁移和 [运营管理迁移](db/migration/2026-11-18-2-activity-admin.sql)。在目标库先核对 `activity.activity_id`、`sc_sku_activity(goods_id, source, channel)` 无重复，生产执行前核对现有同列唯一索引、字段范围及活动编号与十亿起始区间的冲突。DDL 分步提交，若中途失败，先核对已执行的列、索引和表，再补执行剩余语句。若需要回滚应用，先停止管理写入、关闭已发布活动并处理完在途档位团，保留新增表列和历史记录。前版上线前须移除这些运营活动的商品映射或接回旧映射，因为前版不读取开团开关和运营活动的档位发布配置。

### 老带新拼团

商城可在店铺日常拼团及商城大促中使用老带新，也可以通过历史活动管理入口配置。商城通用活动管理接口支持普通单档团。

运营在历史活动草稿中设置 `oldBringsNewEnabled: true` 即可启用老带新，设为 `false` 可关闭。旧草稿、商品映射和已有组队的 `eligibilityShopId` 非空时仍表示已开启，店铺值不参与资格计算。开团时保存启用状态，参团按组队保存的状态判断。档位活动可开启老带新。组队启用老带新时不能使用免拼。

| 用户资格 | 条件 | 可进行的操作 |
| --- | --- | --- |
| 新客 | 账号注册时长严格小于配置天数，且本商城已完成订单数小于等于配置上限 | 参团 |
| 老客 | 注册时长达到配置天数，或本商城已完成订单数超过配置上限 | 开团 |

日常拼团和商城大促可以分别配置活动门槛，默认 7 天、3 笔，一天按 24 小时计算。新开团使用活动门槛，并将同一份门槛随锁单保存到组队。已生效的历史活动缺少活动门槛时沿用该商城的历史配置。参团使用目标组队的门槛，升级前没有快照的团沿用默认值。每次资格判断仍向商城实时查询用户资料。

仅统计当前状态为「已完成」的订单。按默认规则，账号创建 3 天且已有 3 笔已完成订单的用户，仍可在第 4 笔订单锁单时以新客身份参团。第 4 笔订单状态变为「已完成」后，下次资格校验判为老客。团长退单后的转任沿用原流程，老客限制只约束发起开团。

- `/index/calc` 的 `data.customerEligibility` 返回 `canOpen`、`canJoin`、`openRejectCode`、`joinRejectCode`，按活动门槛计算。已有组队的资格看 `data.teamList` 中对应团的 `canJoin` 和 `joinRejectCode`，按该团的门槛快照计算。锁单仍会检查活动状态、名额和用户参与限制。
- `/trade/lock_order` 在开团、按组队 ID 参团和凭邀请码参团时使用相同规则。重复请求已有的未支付订单时直接沿用锁单结果。新客开团返回 `E0047`，老客参团返回 `E0048`，账号资料不可用返回 `E0049`。拒绝后不会占用团员名额。

#### 商城用户资格查询契约

团一团在需要判断老带新资格或活动人群标签时，向该商城配置的 HTTPS 地址发起 GET 请求，查询参数为 `userId`。商城全局开启或本接口单独开启 Bearer 时发送 `Authorization: Bearer <服务凭证>`。两项都关闭时省略该请求头。资格规则由对应活动决定。单次试算或新增锁单最多查询一次，超时为 2 秒，响应体上限为 512 KiB。

```json
{
  "accountCreatedAt": "2026-11-30T18:00:00+08:00",
  "completedOrderCount": 3,
  "audienceTagIds": ["gold-member"]
}
```

三个字段都可省略。老带新校验使用前两项，创建时间为带时区偏移的 ISO 8601 时间，已完成订单数为商城范围内的非负整数，`0` 表示零笔。人群校验读取完整的标签列表，ID 规则为 `[A-Za-z0-9][A-Za-z0-9._:-]{0,63}`，区分大小写。支持标签查询但用户没有标签时返回 `[]`。响应体超过上限时按资格查询不可用处理，商城应完整返回适用的标签。使用 Jackson 时，可通过 `@JsonInclude(JsonInclude.Include.NON_NULL)` 省略字段的 null 值。

- 老带新所需字段缺失、非法或查询失败沿用 `E0049`。
- 活动配置多个标签时，默认要求命中任一标签，也可要求命中全部标签。人群数组有效但未达到活动人群规则返回 `E0058`，需要标签但字段缺失、非法或查询失败返回 `E0059`。
- 普通且不限人群的活动无需配置或访问该接口。无商城归属的历史老带新接口继续使用原 `GROUPBUY_CUSTOMER_PROFILE_URL` 和 `GROUPBUY_CUSTOMER_PROFILE_TOKEN`。

核心与 OPS 共用 [按商城的资格查询配置](../groupbuy-ops/README.md#用户资格查询配置)。

#### 商城查询已登记的人群标签

商城服务端持现有接入凭证调用 `GET /open/v1/group-buy/audience-tags`。团一团根据凭证读取该商城自己的标签。支持可选的 `keyword`（最多 128 字符）、`cursor` 和 `limit`（默认 20，范围 1–100）。使用返回的 `nextCursor` 请求下一页，值为 null 表示已经到末页。

```json
{
  "code": "0000",
  "info": "成功",
  "data": {
    "items": [{"tagId":"gold-member","tagName":"金卡会员","enabled":true,"availableToShops":true}],
    "nextCursor": null
  }
}
```

`tagId` 与商城用户资格查询响应的 `audienceTagIds` 对应。无结果返回空列表。凭证无效返回 HTTP 401，参数非法返回 HTTP 400，标签目录暂时不可用返回 HTTP 503 和 `MALL_AUDIENCE_TAGS_UNAVAILABLE`，商城可稍后重试。开放查询复用核心到 OPS 的现有内部地址和工作区服务凭证。

### 完成订单赚免拼

商城运营继续通过经营设置配置免拼，开关默认关闭，机会门槛默认 2 笔。开关对待成团的订单立即生效，关闭期间仍累计结算完成的订单。累计按商城及精确用户编号记录，同一商城内可以跨店使用。

| 操作 | 商城服务端调用 | 成功响应的 `data` |
| --- | --- | --- |
| 查机会 | `GET /trade/skip_group/balance?userId=buyer-1` | `enabled`、`threshold`、`available`、`ordersUntilNext` |
| 用机会 | `POST /trade/skip_group`，传入 `merchantId`、`userId`、`outTradeNo` | `teamId`、`orderStatus: 4` |

- 普通团团长按原规则锁价并付款。组队仍可成团、且唯一有效订单为团长的已付款订单时，可使用一次机会让原团一人成团。其他团员已锁单未付款也占名额。阶梯团和老带新团禁用免拼。同一订单成功后重试只返回原结果。
- 免拼沿用原订单价格。旧的锁单免拼入口停止接受新订单，曾按旧流程预占的订单仍可继续支付或取消。已有独立免拼价不再用于新开团。
- 付款后等待成团时订单状态为 `1`。自然成团、付款后免拼或虚拟成团时，参与履约的真实已付款订单进入结算完成状态 `4`，每笔只累计一次。
- 商城整单退款成功后走原退款结果入口同步。团一团只扣回退款订单贡献的一笔累计，已使用的免拼机会不返还。余额因为扣回出现缺口时，后续有效订单先抵扣缺口。

已有库在商城、店铺归属和原免拼账本迁移就绪后执行[付款后免拼迁移](db/migration/2026-12-25-post-payment-skip-group.sql)。升级时暂停交易写入，先核对旧账本与账户的累计、占用和消耗，再核对新商城账户的归集结果。已成团的历史订单不补记贡献。未知档位类型的在途团按原规则等待成团。回滚前暂停交易，对账切换后余额，再按迁移说明恢复旧版识别的订单状态。

### 结算 `/trade/settle_order`

```json
{
  "merchantId": "merchant-a",
  "userId": "user01",
  "outTradeNo": "mall-order-001",
  "outTradeNoPayTime": "2027-01-01T10:00:20.000+08:00"
}
```

商城核实渠道支付成功且实收与商城订单应收一致后，使用支付渠道记录的付款时间调用结算。结算请求提交订单标识和付款时间。中台校验订单归属、状态和付款时间，使用原始付款时间检查截止边界，数据库按秒保存付款确认。同一笔付款可重试，只计入成团人数一次。

`isComplete` 为 `true` 表示该请求促成成团，`teamStatus` 表示团当前状态。订单已关单后收到有效付款确认时，返回 `refundRequired: true`。该订单不计入成团人数，商城根据原订单和原支付记录确定退款金额并办理退款。

活动下架或到期时立即停止开团和参团。只有在截止前已付款的锁单可以在补报窗口内继续结算。窗口结束后仍未成团的订单会关闭并通知商城。切换同一商品的活动时，旧团补报可以与新活动售卖并行。已有数据库需先应用[支付补报窗口迁移](db/migration/2026-12-14-3-payment-report-window.sql)。

开启虚拟成团的档位会在开团时固定最低真实付款人数。补报截止后达到门槛时补足名额，保留真实付款数并仅履约真实订单。已有库需先执行[虚拟成团迁移](db/migration/2026-12-23-5-virtual-group.sql)，再升级全部拼团服务实例并启用活动规则。历史团的门槛为空，继续沿用既有结算行为。出现发布问题时先关闭新增活动的虚拟成团配置，已保存门槛的在途团继续由新版本处理，保留已成团记录和通知。

### 退单、组队和邀请

- `POST /trade/refund_order` 传 `merchantId`、`userId`、`outTradeNo`。中台按订单状态完成拼团侧退单，商城根据同步返回结果处理本地订单。需要退款时，按原订单和原支付记录确定金额并办理退款。
- `POST /trade/team_progress/{teamId}?merchantId=merchant-a` 返回组队状态、人数和截止时间。
- `POST /trade/invite` 传 `merchantId`、`userId`、`teamId`。邀请人须是团内成员。
- `GET /trade/orders/{outTradeNo}?merchantId=merchant-a` 补查订单、组队及退款状态。
- 商城确认已退单订单的整单退款成功后，调 `POST /trade/refund_result`，传 `merchantId`、`outTradeNo`、`status: SUCCEEDED`、`outRefundNo`、带时区的 `completedAt`。可重试同一结果，退款尚未成功或只退部分时无需回报。
- 持有团一团签发的历史退款请求号时，回报继续传 `refundRequestId`。历史 `FAILED` 回报省略退款单号和完成时间。

### 全局动态参数

| key | 默认值 | 说明 |
|---|---|---|
| `downgradeSwitch` | `0` | 降级开关，`0` 或 `1`，开启后试算直接拦截 |
| `paymentReportWindowSeconds` | `300` | 支付补报窗口，1 至 3600 秒，各商城共用。按售卖截止时的配置历史计算并保存团补报截止时间，参数修改无需重启 |
| `cutRange` | `100` | 切量比例，整数 0–100，按用户 ID 的哈希分桶判断是否放行 |
| `scBlack` | `s02,c02` | 来源／渠道黑名单，逗号分隔。编码由 1–32 个 ASCII 字母、数字、下划线或短横线组成，整体最多 1024 字符，空字符串表示清除限制 |

使用 `Authorization: Bearer <GROUPBUY_ADMIN_TOKEN>` 调用以下接口。

| 方法 | 路径 | 行为 |
|---|---|---|
| GET | `/admin/group-buy/dcc/config` | 查询参数的已保存值，尚未设置时返回默认值 |
| PUT | `/admin/group-buy/dcc/config/{key}` | 请求体 `{"value":"75"}`，保存并返回 `{key,value}` |
| POST | `/dcc/config/update?key=&value=` | 既有运维入口，沿用原请求参数及响应格式 |

参数值使用字符串。未知参数名及无效值返回 `0002`。成功响应表示值已保存到 Redis 和刷新通知已发出，各实例异步从 Redis 读取最新值。`E0053` 表示值已保存但刷新通知发送失败，此时可重试同一个值。GET 返回持久化值，可用业务探测确认运行实例的状态。

全部核心实例升级后再启用运营写入。滚动发布期间，旧实例可在重启时读取已保存的新值，已有的 `key,value` 内部消息仍可由新版订阅器处理。

### 订单与邀请人用户编号比较

订单 `user_id` 按原始字符串精确比较。已有库先记录现有列排序规则，再执行 [订单用户编号迁移](db/migration/2026-12-23-6-order-user-id-collation.sql)。迁移保留原有编号、字段长度和索引列，需目标 MySQL 支持 `utf8mb4_0900_bin`。回滚时恢复迁移前记录的排序规则，并核对活动参与次数。

订单用户编号迁移完成后，先记录 `invite.invite_user_id` 的现有排序规则，再执行[邀请码邀请人编号迁移](db/migration/2026-12-25-invite-user-id-collation.sql)，使查询同团已有邀请码时也按原始用户编号精确匹配。已有邀请码及其邀请人绑定继续有效。曾收到其他成员邀请码的用户，可以重新申请自己的邀请码。回滚应用版本时可保留该列排序规则。如果同团的有效邀请码会在旧规则下匹配到多条记录，应保留新排序规则，避免按用户查询时无法返回唯一码。

### 商城交易回调

中台使用开团时保存的投递目标发送成团、超时及虚拟成团余单关单通知。HTTPS 与 MQ 使用相同的事件内容和事件编号。消息中的 `mallId` 为平台商城编号，`merchantId` 为该商城自己的店铺编号。

- **HTTPS**：商城验证签名及时间窗口，核对事件头与消息体的 `eventId` 一致，按事件 ID 幂等接收，返回 HTTP 2xx 和响应体 `success` 确认送达。
- **MQ**：内部商城共用 Topic Exchange，默认名为 `groupbuy.internal.mall.trade`，部署可用 `GROUPBUY_INTERNAL_MALL_NOTIFY_EXCHANGE` 覆盖，修改需重启。交换机名称为 1 至 255 个 ASCII 字符，首字符为字母或数字，其余字符允许字母、数字、点、下划线与连字符。交换机须与已有内部补偿交换机区分，避开 RabbitMQ 保留名称。平台运维在同一 vhost 预建交换机和每个商城的队列，绑定 `mall.<mallId>.#` 接收本商城的全部交易通知，也可按下表精确绑定。商城账号仅有对应队列的读权限。允许自助绑定时，须配置 RabbitMQ Topic 权限，限制该账号可绑定的商城路由。商城按 `eventId` 幂等处理，持久化消息获得 RabbitMQ 确认且成功路由后标记已投递。
- **升级**：先执行 [商城 MQ 通知迁移](db/migration/2026-12-23-8-mall-team-notify-mq.sql)、[商城归属和通道迁移](db/migration/2026-12-24-mall-platform-notify.sql)及[首任开发者迁移](db/migration/2026-12-24-mall-platform-owner.sql)，再升级全部核心实例和运营服务。存量商城归为开放平台，新团使用 HTTPS，已保存的组队与任务继续走各自的快照。此前已登记的内部商城可继续使用其精确 MQ 路由。切换共用交换机前先创建新队列绑定，再重新保存商城的 MQ 配置。原组队及通知补偿全部结束前，保留原队列绑定和商城归属。修改全局交换机后，同样需要重新保存商城的 MQ 配置才对新团生效。首批内部商城在内部平台登记。升级前使用 `GROUPBUY_MALL_MQ_ROUTES` 的商城须核对实际归属和新团配置，再移除旧部署变量。
- **回退**：先停止登记内部商城与新增内部组队，处理已落库的内部通知和 MQ 组队，保留其 RabbitMQ 绑定。评估旧运营版本的可见范围及旧核心的通知契约后，再回退整套应用。商城归属和投递字段保留在数据库中供再次升级。

| 事件 `type` | MQ 路由键 | 商城处理 |
| --- | --- | --- |
| `TEAM_COMPLETED` | `mall.<mallId>.team.completed` | 按 `outTradeNos` 逐单校验当前订单状态，再为仍可履约的订单发货 |
| `TEAM_TIMEOUT` | `mall.<mallId>.team.timeout` | 按 `outTradeNos` 逐笔核对实际支付状态，未支付的关单，已支付的退款 |
| `ORDER_CLOSE_REQUIRED` | `mall.<mallId>.order.close-required` | 虚拟成团后，核对单个未计入成团的 `outTradeNo`，未支付则关单，已支付则退款。按事件 ID 幂等处理 |

不同事件可能因重试而乱序到达。商城收到成团通知时，应按本地订单当前状态推进履约，跳过退款中、已退款和已关闭的订单，并正常确认该事件。关单、退款和履约并发时，以同一订单的原状态作为更新条件。验收覆盖退款先处理、成团通知后重试的场景，确认已退款订单不会发货，其他符合条件的团员订单仍可履约。

虚拟成团继续使用 `TEAM_COMPLETED` 和同一组队事件 ID，增加 `completionMode: "VIRTUAL"`、`realPaidCount`（真实付款人数）、`virtualFilledCount`（补足人数）。`outTradeNos` 仅含需要履约的真实订单。其余锁单以单笔关单事件通知，关单后收到有效支付上报时仍以 `refundRequired` 告知商城退款。

示例：

```json
{"eventId":"MALL_TEAM:TEAM123","type":"TEAM_TIMEOUT","mallId":"mall-a","merchantId":"merchant-a","activityId":100123,"teamId":"TEAM123","outTradeNos":["mall-order-001"]}
```

签名头为 `X-GroupBuy-Timestamp`（Unix 秒）、`X-GroupBuy-Event-Id` 和 `X-GroupBuy-Signature`。签名使用商城独立密钥对「时间戳、换行、原始 HTTP 请求体」计算 HMAC-SHA256，输出十六进制。商城将领取的签名密钥按 Base64 解码后用于验签。切换方式见[回调签名密钥管理](#回调签名密钥管理)。内网商城可以由部署侧通过 `GROUPBUY_MALL_WEBHOOK_PINNED_IPS` 登记主机名到固定 IP 的映射。

组队终态和通知任务同事务入库。HTTPS 与 MQ 独立按商城轮转扫描，分别使用专用线程池。HTTPS 在共享 Redis 上为每家商城提供两个发送位，因此所有 Core 实例合计最多同时向同一家商城发两个 HTTPS 请求。每个事件仍使用独立的事件锁，持锁到结果写回。线程已满、未获得发送位或任务尚未到期时，继续保留任务，不计入投递次数。取得发送权后，在发出前记录本次尝试和恢复时间。

成团、超时和虚拟成团余单关单通知均最多自动投递 5 次。前 4 次失败后，从每次结果写回计起，分别等待 30 秒、2 分钟、5 分钟、15 分钟再允许领取。等待时间合计 22 分 30 秒，实际时间还包括发送、扫描及可用容量等待。第 5 次失败后，由平台通过现有商城通知管理接口重试。重试清零次数、恢复为可立即扫描的待投递任务，并沿用原事件 ID、目标和内容。若发送结果未能写回，已登记的次数仍保留，任务到恢复时间后继续处理。前四次尝试可在预设退避时间后再发，第五次结果未知时在 30 秒后转为失败，不再自动发送。商城仍按事件 ID 幂等处理。

部署先应用[商城通知并发与重试迁移](db/migration/2026-12-24-mall-notify-dispatch.sql)。滚动发布时，先以 `groupbuy.mall-notify.dispatch.enabled=false` 启动新版 Core，等全部旧版 Core 退出后再开启新版扫描，避免旧发送器忽略重试到期时间和商城发送位。暂停扫描期间，交易继续记录通知任务。存量待发和待重试任务在恢复后可立即领取，保留已用次数。部署可配置 `groupbuy.mall-notify.dispatch.http-threads`、`mq-threads` 分别设定每进程的 HTTPS 与 MQ 线程数（默认 8、4），`scan-delay-ms` 设置各通道的扫描间隔（默认 2000 毫秒）。前述配置项均使用同一前缀并在启动时读取。

商城跟踪超时关单及资金退款，根据原订单和原支付记录确定退款金额。已退单订单的整单退款成功后，通过 `/trade/refund_result` 回报结果。旧交易链路沿用原 HTTP 或 MQ 约定，拼团内部退单 MQ 继续用于库存补偿。

### 回调签名密钥管理

外部商城负责人或具有 `WEBHOOK_KEY` 权限的成员从开发者中心生成新密钥。生成只更新待启用版本，明文为 32 个随机字节的标准 Base64 编码，仅返回一次。若未保存，只能重新生成。生成和启用都递增操作版本，密钥标识采用生成时的版本号，因此可跳号。已有签名保持到启用事务提交。商城应先在全部接收实例部署新旧双密钥验签，启用后等待在途请求结束再移除旧密钥。

**部署顺序**

1. 备份商城配置。老库在完成商城归属迁移后执行 [2026-12-26-1-webhook-key.sql](db/migration/2026-12-26-1-webhook-key.sql)，新库执行 [初始化脚本](../db/init.sql)，二者不要重复执行。新增四列和审计表，原商城初始版本为 0，不改接口凭证、组队或通知任务。
2. 由部署侧安全注入 `GROUPBUY_WEBHOOK_MASTER_KEY`，值为 32 个安全随机字节的标准 Base64 编码。所有 Core 实例使用同一个值，启动时加载。禁止写入仓库、日志和浏览器。主密钥用于 AES-GCM 加密存储，以商城编号和生成版本作为附加认证数据。安全备份主密钥，保留与数据库备份对应的版本。不可直接替换主密钥，需先完成已有密文的受控重加密。
3. 保留 `GROUPBUY_MALL_WEBHOOK_SIGNING_KEYS`。该变量为商城编号到 Base64 签名密钥的 JSON 对象，解码后至少 32 字节，用于内部 HTTPS 商城和未启用自助密钥的已有商城。主密钥未配置时自助写入不可用，格式非法则启动失败。数据库读取或已启用密钥解密失败走通知失败补偿，不尝试旧密钥。MQ 不依赖回调密钥。
4. 滚动升级全部 Core 后再发布 OPS 和前端。旧版实例仍使用部署侧密钥，混跑期间不得开放切换。通过受控管理网络并保护 OPS 与 Core 的传输，禁止记录请求凭证和响应正文。新商城首次开团前在开发者中心确认已启用回调签名。首笔交易核对收款、事件编号、验签和应答。

**回执与补偿**

每次 HTTPS 投递均读取当时生效的密钥，重试保留原目标、事件编号和消息体。生成和启用使用相同商城的条件更新，并将操作人、操作版本、动作和时间写入 `group_buy_webhook_key_audit`。操作记录写入失败时密钥变更一起回滚。状态冲突返回 `E0061`，缺少主密钥返回 `E0062`。管理请求失败先查询当前版本，前端不要自动重发生成请求。

**回滚**

先停止自助变更，保留新增列、操作记录和主密钥。若尚未启用新版本，可先回滚前端及 OPS，再回滚 Core。若已经启用，优先保留兼容新密文的 Core。必须回滚 Core 时，先与商城核对旧版部署配置能使用的签名密钥并确认所有接收端可以验签，核对失败通知和未完成任务，再切换发送方。若不能恢复匹配签名，保留新版投递能力并修复配置，避免旧版发出无法验签的通知。

## 定时任务

| 任务 | 频率 | 说明 |
|---|---|---|
| `MallTradeNotifyJob` | 默认每 2 秒 | HTTPS 与 MQ 分开投递商城成团、超时和余单关单通知 |
| `TeamSuccessNotifyJob` | 每 10 秒 | 补偿发送拼团完成回调 |
| `OrderRefundNotifyJob` | 每 10 秒 | 补偿发送退单回调 |
| `HeaderRefundNotifyJob` | 每 10 秒 | 补偿发送团长退单补偿回调 |
| `TeamTimeOutRefundJob` | 默认每 10 秒 | 支付补报截止后判定虚拟成团，处理其余超时订单并失效邀请码 |

多实例部署时，各任务通过 Redis 分布式锁协调执行。超时退单固定本轮扫描截止时间，支付补报窗口每批最多开启 500 个组队，已到补报截止的组队和待退单订单分别每页 100 条。每批先尝试虚拟成团，再处理退单、邀请码失效和组队终态。任务锁自动续期，失去锁后停止处理，未退成功的订单留到下一轮。

## 测试

测试代码位于 `groupbuy-core-app/src/test/java`：

| 目录 | 类型 | 说明 |
|---|---|---|
| `test/unit` | 单元测试 | 基于 Mockito，不依赖 MySQL / Redis / RabbitMQ，可直接运行 |
| `test/domain` | 集成测试 | 启动 Spring 上下文，需要先准备好外部服务与测试数据 |

核心模块默认跳过测试。使用 JDK 17 在仓库根目录执行以下命令，可显式运行纯单元测试。

```bash
mvn -f groupbuy-core/pom.xml -DskipTests=false -Dtest='**/unit/**/*Test' -Dsurefire.failIfNoSpecifiedTests=false test
```

集成测试需要独立的 MySQL、Redis 和 RabbitMQ 环境，按测试类显式运行。

## 分支与提交规范

- 主干分支：`master`
- 功能分支：`开始日期-功能英文名`，例如 `2025-10-16-refund-order`、`2026-10-27-fix-p0-bugs`，开发完成后合并回 `master`
- 提交信息：`类型: 中文描述`，例如 `feat: 邀请返利`、`fix: 修正拼团超时退单定时任务的执行频率`

## Java SDK 协议基线

公开 HTTP 契约继续由 Core 和 OPS 定义。[协议样本](../contracts/groupbuy/v1/manifest.json)仅作为测试资源。变更接口时同步维护成功和失败样本、原始回调字节、SHA-256 摘要和 SDK 双向测试。SDK 不负责资金退款、商品库存和订单履约。参见[接入指南](../groupbuy-sdk-java/README.md)。本次商城服务配置版本列位于 OPS 侧，交易回调地址仍以开团时绑定的目标为准。

## 开发者诊断

已有 MySQL 8 执行 [2026-12-26-2-developer-tools.sql](db/migration/2026-12-26-2-developer-tools.sql)，新增独立测试目标、通知查询索引及调用日志表。与 OPS 共用数据库。所有实例配置相同的 `GROUPBUY_DEVELOPER_LOG_DAYS`（1–365 天，默认 30），由 Core 定时清理。部署后按商城在 Core 配置 `GROUPBUY_MALL_TEST_WEBHOOK_ALLOWED_URLS`，只有已批准并由配置成员登记的完整地址才能接收模拟事件，未配置则禁用模拟发送。两个参数均于启动时读取。

商城试算响应新增可选 `trialRequestId`，锁单可透传，不改变业务和幂等判定。正式开团拒绝路径以 `/trade/test-notify` 结尾的测试地址，不能将旧团的地址修改为联调目标。上线前先核对存量正式目标没有占用保留路径。实际调用只记录经过认证的固定操作，日志异步入库，不能用作财务或投递的最终凭证。管理 API 位于受保护的 `/admin/group-buy/malls/{mallId}/diagnostics`，只允许通过 OPS 的 EXTERNAL 范围调用，不能直接开放给商城。

[开发者接口、签名协议、排障与回退](../docs/developer-tools.md)
