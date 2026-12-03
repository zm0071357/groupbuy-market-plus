# groupbuy-market-plus 拼团营销服务

面向电商商城的**拼团营销中台**。商城负责商品、下单与支付；本服务负责拼团价格试算、组队、锁单、结算、退单、邀请返利，并在拼团完成或退单时通过 HTTP / MQ 回调通知商城。

## 功能概览

| 能力 | 说明 |
|---|---|
| 商品页试算 | 按活动配置计算原价、优惠金额、实付价，支持直减 / 满减 / 折扣 / 满折扣 / N 元购 5 种优惠，支持人群标签限定 |
| 拼团组队 | 支持普通拼团和自选档位团，Redis 按组队目标人数抢占名额，团长额外 95 折 |
| [老带新拼团](#老带新拼团) | 按平台注册时长和全平台已完成订单数区分新老客，老客开团、新客参团 |
| [完成订单赚免拼](#完成订单赚免拼) | 同一来源和渠道下，每累计 2 笔符合条件的拼团订单可换 1 次免拼 |
| [活动运营管理](#运营管理接口) | 提供选品、草稿维护、价格预览、发布和下架接口 |
| 锁单 | 用户下单时占用组队名额，同一外部交易单号幂等 |
| 结算 | 商城支付成功后结算，凑满人数即拼团完成并触发回调 |
| 退单 | 区分「未成团未支付 / 未成团已支付 / 已成团已支付」三种场景，团长退单自动转移团长身份并通知新团长 |
| 超时处理 | 定时扫描超时未成团的组队自动退单，同时失效对应邀请码 |
| 邀请返利 | 为组队生成唯一邀请码，被邀请人凭码参团，成团回调中携带邀请人列表 |
| 回调通知 | HTTP 或 RabbitMQ 两种方式，回调任务落库，失败定时补偿，最多重试 5 次 |
| 动态配置 | 降级开关、按用户切量、来源渠道黑名单，通过 Redis 发布订阅实时生效，无需重启 |

## 技术栈

| 类别 | 选型 |
|---|---|
| 语言 / 框架 | Java 17、Spring Boot 2.7.12 |
| 持久层 | MyBatis 2.1.4、MySQL 8 |
| 缓存 / 分布式锁 | Redis（Redisson 3.26.0） |
| 消息队列 | RabbitMQ（spring-boot-starter-amqp） |
| 其他 | OkHttp（HTTP 回调）、Guava、Fastjson2、Lombok |

## 工程结构

项目按 DDD 分层拆为 6 个 Maven 模块：

```
groupbuy-market-plus
├── groupbuy-market-plus-api             对外接口定义、请求 / 响应 DTO
├── groupbuy-market-plus-app             启动类、配置类、MyBatis 映射文件、测试
├── groupbuy-market-plus-domain          领域层：activity（试算）/ tag（人群标签）/ trade（交易）
├── groupbuy-market-plus-infrastructure  仓储实现、DAO、Redis / MQ / HTTP 适配、动态配置
├── groupbuy-market-plus-trigger         入口层：HTTP 接口、定时任务、MQ 监听
└── groupbuy-market-plus-types           通用组件：规则树、责任链、注解、枚举、异常
```

### 流程编排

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
    G-->>M: 订单号、实付价
    Note over M: 用户完成支付
    M->>G: /trade/settle_order 结算
    G->>DB: 更新订单与组队进度，满员则写入回调任务
    G-->>M: 是否成团
    G-)M: 拼团完成回调（HTTP / MQ，失败定时补偿）
```

## 快速开始

### 1. 环境要求

| 依赖 | 版本 / 说明 |
|---|---|
| JDK | **17**。项目使用的 Lombok 1.18.26 不兼容 JDK 21，在 JDK 21 下编译会报 `NoSuchFieldError: JCTree$JCImport` |
| Maven | 3.6+ |
| MySQL | 8.x，库名 `groupbuy-market-plus` |
| Redis | 用于名额抢占、分布式锁、动态配置 |
| RabbitMQ | 用于 MQ 回调与退单消息 |

### 2. 数据库

基础表需要自行准备。升级已有数据库时，按以下顺序执行尚未应用的迁移。

1. [自选档位](db/migration/2026-11-18-tiered-group-buy.sql)
2. [活动运营管理](db/migration/2026-11-18-2-activity-admin.sql)
3. [免拼账本](db/migration/2026-11-18-3-earned-skip-group.sql)
4. [老带新活动与组队开关](db/migration/2026-11-18-4-old-brings-new.sql)

涉及的数据表：

| 表 | 用途 |
|---|---|
| `activity` | 拼团活动配置（目标人数、有效时长、参与次数上限、人群标签等） |
| `discount` | 优惠配置（优惠类型、营销计划 ZJ/MJ/ZK/MZK/N、计算表达式、人群标签） |
| `sku` | 商品信息 |
| `sc_sku_activity` | 来源、渠道、商品与活动的关联，及该映射的可选拼团档位 |
| `crowd_tags` / `crowd_tags_user` / `crowd_tags_job` | 人群标签、标签用户、标签任务 |
| `group_buy_team` | 拼团组队（含开团档位、人数、价格、状态、有效期及回调配置） |
| `group_buy_team_order` | 拼团订单（外部交易单号、价格、状态、邀请人） |
| `notify_task` | 回调任务（按 `task_id` 唯一标识，建议为其建立唯一索引） |
| `invite` | 邀请码 |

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

编辑 `groupbuy-market-plus-app/src/main/resources/application-dev.yml`，填写以下连接信息（默认留空）：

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
java -jar groupbuy-market-plus-app/target/groupbuy-market-plus-app.jar
```

也可以在 IDE 中直接运行 `groupbuy-market-plus-app` 模块的 `groupbuy.market.plus.Application`。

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
| POST | `/trade/team_progress/{teamId}` | 查询组队进度 |
| POST | `/trade/invite` | 生成邀请码 |
| POST | `/dcc/config/update?key=&value=` | 推送动态配置 |

运营接口见[活动运营管理](#运营管理接口)。老带新活动的试算和锁单均使用[同一套新老客规则](#老带新拼团)。

### 商品页试算 `/index/calc`

```json
{
  "userId": "user01",
  "goodsId": "9890001",
  "source": "s01",
  "channel": "c01"
}
```

有资格的用户在 `data.tiers` 中收到可选开团档位，每档包含 `tierId`、`targetCount`、`memberPrice` 和 `leaderPrice`。普通团和不具备资格的用户返回空档位列表。可加入的档位组队在 `teamList` 中携带开团时的 `tierId` 和 `memberPrice`，改价后仍按该组队的价格参团。

### 锁单 `/trade/lock_order`

```json
{
  "userId": "user01",
  "teamId": "",
  "activityId": 100123,
  "goodsId": "9890001",
  "source": "s01",
  "channel": "c01",
  "inviteId": "",
  "outTradeNo": "商城侧订单号",
  "notifyConfig": {
    "notifyType": 1,
    "notifyUrl": "http://商城地址/group_buy_notify",
    "headerRefundNotifyUrl": "http://商城地址/header_refund_notify"
  }
}
```

- `teamId` 为空表示开团（成为团长），不为空表示加入该组队。
- `inviteId` 为邀请码，凭码参团时填写。只传邀请码也会解析出参团组队。
- 自选档位团开团时传入 `tierId`（如 `1`），参团时可省略。如同时传入，必须和已选组队的档位一致。档位团须在同一来源和渠道内参团。普通团省略 `tierId`。
- 锁单成功返回 `teamId`，商城可以用它查询进度或生成邀请。重复请求同一笔未支付订单时返回原组队和原金额。
- `notifyType`：`1` HTTP（填 `notifyUrl`、`headerRefundNotifyUrl`），`2` MQ（填 `notifyMQ`、`refundNotifyMQ`、`headerRefundNotifyMQ`）。

锁单响应的 `deductionPrice` 是总优惠，等于 `originalPrice - payPrice`，包含团长额外优惠。未支付订单重试时按原订单金额返回。用户不具备活动参与资格时返回 `E0033`，参团商品与开团商品不一致时返回 `E0034`。自选档位缺失、无效或与组队不一致时返回 `E0035`，档位配置校验失败返回 `E0036`，档位团来源或渠道不一致返回 `E0037`。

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

运营在活动草稿中设置 `oldBringsNewEnabled: true` 即可启用老带新，设为 `false` 可关闭。旧草稿、商品映射和已有组队的 `eligibilityShopId` 非空时仍表示已开启，店铺值不参与资格计算。开团时保存启用状态，参团按组队保存的状态判断。档位活动可开启老带新，免拼与老带新互斥（`E0050`）。

| 用户资格 | 条件 | 可进行的操作 |
| --- | --- | --- |
| 新客 | 账号创建未满 7 天（168 小时），且全平台已完成订单不超过 3 笔 | 参团 |
| 老客 | 账号创建满 7 天（168 小时），或全平台已完成订单达到 4 笔 | 开团 |

仅统计当前状态为「已完成」的订单。账号创建 3 天且已有 3 笔已完成订单的用户，仍可在第 4 笔订单锁单时以新客身份参团。第 4 笔订单状态变为「已完成」后，下次资格校验判为老客。团长退单后的转任沿用原流程，老客限制只约束发起开团。

- `/index/calc` 的 `data.customerEligibility` 返回 `canOpen`、`canJoin`、`openRejectCode`、`joinRejectCode`。
- `/trade/lock_order` 在开团、按组队 ID 参团和凭邀请码参团时使用相同规则。重复请求已有的未支付订单时直接沿用锁单结果。新客开团返回 `E0047`，老客参团返回 `E0048`，账号资料不可用返回 `E0049`。拒绝后不会占用团员名额。

#### 商城账号信息查询契约

通过 `GROUPBUY_CUSTOMER_PROFILE_URL` 配置商城固定查询地址，可使用 `GROUPBUY_CUSTOMER_PROFILE_TOKEN` 配置 Bearer 令牌，两项默认均为空，变更后随应用重启生效。拼团服务发起 GET，仅附带由可信商城接入方提供的 `userId`。商城返回 HTTP 2xx 和 `{"accountCreatedAt":"2026-11-30T18:00:00+08:00","completedOrderCount":3}`。创建时间为带时区偏移的 ISO 8601 时间，已完成订单总数为非负整数，由商城在全平台范围按订单当前状态汇总。调用总超时为 2 秒。

已执行 [老带新迁移](db/migration/2026-11-18-4-old-brings-new.sql) 的环境无需新增迁移。切换前先部署并验证新商城查询接口。已有老带新活动和组队启用状态会保留，应协调切换所有应用实例，避免同时执行两套资格规则。回滚旧版前下架按平台规则配置的老带新活动并处理完在途团，恢复旧商城查询配置后切回旧版。需要在旧版重新启用活动时，应使用有效的店铺配置。

### 完成订单赚免拼

在运营活动草稿、预览和发布配置中增加 `skipGroupEnabled: true` 与 `skipGroupPrice: 75.00`。免拼价是最终实付价，范围为 0.01 元到商品原价，精确到分。旧草稿省略这两个字段时自动关闭免拼。活动仍可配置常规档位供用户选择。

- 一个用户在同一来源和渠道下跨活动累计，每两笔已支付且已成团的普通团或档位团订单换一次免拼。以功能上线后的成团为起点。免拼订单不计入累计。
- 活动开放免拼且用户符合原有参与资格时，`/index/calc` 在 `data.skipGroup` 返回 `payPrice`、`available` 和 `ordersUntilNext`。后者表示再有几笔有效订单可以增加一次可用机会，包含退款后的抵扣。
- 由可信商城调用方传入已认证的用户标识，免拼机会沿用现有拼团交易的用户归属。免拼锁单在原请求中传 `skipGroup: true`，省略 `teamId`、`inviteId` 和 `tierId`。成功时占用一次机会并锁价，支付即成团，并沿用现有成团回调。未支付退单或超时归还占用。免拼订单支付后的退款保留已用次数。
- 曾累计过的订单退单时扣回一笔进度。已用机会超过退款后的可赚取次数时，后续有效订单先弥补缺口。重复结算、重复退款及同一未支付订单重试均沿用现有幂等口径。
- 免拼未开放或价格配置无效返回 `E0044`，免拼机会不足返回 `E0045`，免拼请求携带组队、邀请码或档位，或其他用户尝试加入免拼组队时返回 `E0046`。

先执行档位迁移、运营管理迁移，再执行 [免拼账本迁移](db/migration/2026-11-18-3-earned-skip-group.sql)。目标库先核对现有交易标识长度与字符排序规则，账本的用户、来源和渠道应与交易表使用相同的标识口径。新应用实例全部部署后再启用免拼价，避免旧实例跳过订单累计或机会结算。回滚前停止开启新免拼活动，把现有映射的免拼价格清空，并等待在途免拼订单支付或退单结束。保留账本和组队标记以便恢复发布。

### 结算 `/trade/settle_order`

```json
{
  "userId": "user01",
  "outTradeNo": "商城侧订单号",
  "outTradeNoPayTime": "2026-10-27T10:00:00.000+08:00",
  "source": "s01",
  "channel": "c01"
}
```

响应中 `isComplete` 为 `true` 表示本次结算使拼团完成。

### 退单 `/trade/refund_order`

```json
{
  "userId": "user01",
  "outTradeNo": "商城侧订单号",
  "source": "s01",
  "channel": "c01"
}
```

### 生成邀请码 `/trade/invite`

```json
{ "userId": "user01", "teamId": "TEAM12345678" }
```

### 动态配置 `/dcc/config/update`

| key | 默认值 | 说明 |
|---|---|---|
| `downgradeSwitch` | `0` | 降级开关，`1` 开启后试算直接拦截 |
| `cutRange` | `100` | 切量比例（0–100），按用户 ID 哈希取模判断是否放行 |
| `scBlack` | `s02,c02` | 来源 / 渠道黑名单，逗号分隔，命中则禁止结算 |

示例：`POST /dcc/config/update?key=scBlack&value=s02,c02,c03`

### 回调内容

拼团完成时向商城回调：

```json
{
  "teamId": "TEAM12345678",
  "outTradeNoList": ["订单号1", "订单号2", "订单号3"],
  "inviteUserIdList": ["邀请人ID"]
}
```

MQ 回调收到 RabbitMQ 发布确认且消息未被退回后记为成功。拒绝确认、消息退回和确认超时按回调失败进入补偿。商城侧按业务标识幂等处理，补偿可能重复发送同一回调。

## 定时任务

| 任务 | 频率 | 说明 |
|---|---|---|
| `TeamSuccessNotifyJob` | 每 10 秒 | 补偿发送拼团完成回调 |
| `OrderRefundNotifyJob` | 每 10 秒 | 补偿发送退单回调 |
| `HeaderRefundNotifyJob` | 每 10 秒 | 补偿发送团长退单补偿回调 |
| `TeamTimeOutRefundJob` | 每 15 分钟 | 超时未成团的组队自动退单，并失效邀请码 |

多实例部署时，各任务通过 Redis 分布式锁保证同一时刻只有一个实例执行。

## 测试

测试代码位于 `groupbuy-market-plus-app/src/test/java`：

| 目录 | 类型 | 说明 |
|---|---|---|
| `test/unit` | 单元测试 | 基于 Mockito，不依赖 MySQL / Redis / RabbitMQ，可直接运行 |
| `test/domain` | 集成测试 | 启动 Spring 上下文，需要先准备好外部服务与测试数据 |

> `groupbuy-market-plus-app/pom.xml` 中 surefire 配置了 `skipTests=true`，`mvn test` 默认不会执行测试，请在 IDE 中运行测试类。

## 分支与提交规范

- 主干分支：`master`
- 功能分支：`开始日期-功能英文名`，例如 `2025-10-16-refund-order`、`2026-10-27-fix-p0-bugs`，开发完成后合并回 `master`
- 提交信息：`类型: 中文描述`，例如 `feat: 邀请返利`、`fix: 修正拼团超时退单定时任务的执行频率`
