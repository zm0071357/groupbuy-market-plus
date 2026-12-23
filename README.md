# 团一团开放平台

团一团为第三方商城提供拼团营销能力。商城接入一次，旗下店铺就可以从自己的商城后台进入团一团，创建日常拼团或报名商城大促。消费者在原商城开团、参团和支付，团一团负责计算拼团价、管理组队和名额，并把成团或失败的结果通知商城。

## 开放平台首页

![团一团开放平台首页，顶部可进入产品介绍、API 文档和常见问题](docs/images/open-platform-home.png)

启动前端后，打开 Vite 输出的地址即可进入首页。访客可直接访问「API 文档」和「常见问题」，商城开发者从首页注册或登录，进入开发者中心管理接入。 [前端启动说明](groupbuy-ops-web/README.md#本地运行)

## 谁在使用

| 使用者 | 能做什么 |
| --- | --- |
| **团一团运营** | 在工作台跟踪商城入驻进度，审核申请、核对登记结果、管理商城接入状态，并处置违规活动。 |
| **商城开发者** | 提交接入申请，管理商城凭证、接入配置和开发者成员权限。 |
| **商城运营** | 组织商城大促、审核店铺报名，在商城运营工作台查看本商城的活动、店铺拼团情况和订单。 |
| **店铺员工** | 获得商城授权后免登录进入本店工作区，配置日常拼团、报名大促，查询本店组队和订单。 |

商城运营工作台按商城隔离，商家运营工作台按店铺隔离。员工退出商城或权限变化后，团一团在后续请求中核验当前授权。店铺首次成功进入时，按商城和店铺编号建立关联并记录首次接入时间。

## 两种活动怎么开展

- **店铺日常拼团**。店员选一个 SKU，配置普通拼团、阶梯拼团、老带新或免拼，保存并发布。阶梯拼团各档共用同一个 SKU，分别设置成团人数和价格。开场前可修改活动，开场时通过复核后按店铺最后确认的价格生效。 [日常拼团规则](docs/shop-daily-groupbuy-design.md)
- **商城大促**。商城发布大促规则和排期，店铺逐 SKU 提交报价，商城审核后由团一团复核并生效。需要修改已批准方案时，原方案保留至复审通过。商品下架后停止新增开团和参团，已有订单按原规则处理。 [大促报名规则](docs/shop-campaign-enrollment.md)

### 老带新活动门槛

创建或编辑店铺日常拼团、商城大促草稿时，选择「老带新」可设置本场新客门槛。默认须同时满足「注册未满 7 天」和「已完成订单不超过 3 笔」。大促由商城统一设置，报名店铺共用。组队继续使用开团时保存的门槛，用户资料由原商城提供。

已有数据库在升级前应用[活动门槛迁移](groupbuy-core/db/migration/2026-12-23-1-activity-customer-rule.sql)，再依次升级拼团核心、OPS 和前端。新库使用[初始化脚本](db/init.sql)。

## 商城玩法设置与平台违规下架

商城运营在「经营设置」管理普通、阶梯、老带新、免拼及优惠方式。常规玩法和优惠方式默认开放，免拼默认关闭。新活动和报价按商城现行规则校验。已发布的日常排期和大促已批准的 SKU 方案继续执行。

平台运营在「活动监管」可下架待开场或在售的日常活动或大促 SKU，并填写原因。下架是终态，待开场对象停止生效，在售对象停止新增开团和参团。已有锁单按支付补报规则处理，已成团订单继续履约。

## 一家商城如何接入

1. **申请接入**。商城开发者注册并提交申请。团一团运营审核通过后，平台自动登记商城、分配 `mallId`，负责人可领取接入凭证。
2. **配置后台入口和商品服务**。商城提供员工授权核验、单店 SKU 搜索与批量复核。商城运营和店员分别从商城后台进入相应工作台。
3. **接通消费者交易**。商城调用试算和锁单接口处理开团、参团，并向团一团上报支付结果。团一团通知整团结果，商城据此履约、关单或退款。

商城维护稳定且不复用的店铺编号。单点登录的 `externalShopId` 与交易接口的 `merchantId` 均填写这个编号。团一团从接入凭证识别 `mallId`，按商城和店铺编号隔离数据。

**商城负责**账号、店铺、商品、库存、下单、收款、退款和履约。**团一团负责**拼团活动、规则试算、组队名额、锁单、拼团结算和结果通知。商城是商品与订单的权威来源，团一团维护拼团侧活动和执行状态。

| 要接入的能力 | 查看文档 |
| --- | --- |
| 商城与店铺授权登录 | [单点登录与授权核验](docs/shop-sso-authorization-protocol.md) |
| SKU 搜索与开场前复核 | [商城商品服务](docs/mall-sku-service-contract.md) |
| 老带新用户资格查询 | [按商城配置查询服务](groupbuy-ops/README.md#老带新资格查询配置) |
| 老带新新客门槛 | [活动规则与开团快照](groupbuy-ops/README.md#老带新门槛) |
| 平台、商城和商家的工作台 | [三个运营工作台](docs/operations-workbenches.md) |
| 试算、锁单、支付上报及回调 | [拼团核心服务](groupbuy-core/README.md) |
| 查询组队进度、补查订单和退款状态 | [查询接口](groupbuy-core/README.md#退单组队和邀请) |

## 项目与本地运行

| 应用 | 职责 | 默认入口 |
| --- | --- | --- |
| [`groupbuy-core`](groupbuy-core/README.md) | 商城登记、活动执行、拼团交易与通知 | dev 端口 `8091` |
| [`groupbuy-ops`](groupbuy-ops/README.md) | 开放平台认证、入驻审核、活动编排及工作台接口 | 端口 `8092` |
| [`groupbuy-ops-web`](groupbuy-ops-web/README.md) | 开发者中心及三个运营工作台 | 以 Vite 启动输出为准 |

本地使用 JDK 17、Maven、Node.js 22.12 或以上版本。按[核心服务配置](groupbuy-core/README.md#快速开始)和[开放平台后端配置](groupbuy-ops/README.md#启动与测试)准备 MySQL、Redis、RabbitMQ 和邮箱等依赖。新库使用 [MySQL 8 初始化脚本](db/init.sql)，已有库按核心和 [OPS 数据升级说明](groupbuy-ops/README.md#数据升级)执行相应迁移。

已初始化首版结构且尚无旧编号业务数据的环境，暂停业务写入后，在已有迁移全部完成的基础上执行[核心店铺编号迁移](groupbuy-core/db/migration/2026-12-21-4-mall-shop-identity.sql)和[运营店铺编号迁移](groupbuy-ops/db/migration/2026-12-21-8-mall-shop-identity.sql)，同批更新核心和运营服务后恢复写入。两份迁移只调整结构。

```bash
mvn clean verify
npm --prefix groupbuy-ops-web ci
npm --prefix groupbuy-ops-web run build
```

将 OPS 的 `GROUPBUY_CORE_BASE_URL` 指向核心服务，本地默认地址为 `http://127.0.0.1:8091`。OPS 的 `GROUPBUY_CORE_ADMIN_TOKEN` 应与核心服务的 `GROUPBUY_ADMIN_TOKEN` 一致。构建后，在仓库根目录分别启动两个后端和前端。

```bash
java -jar groupbuy-core/groupbuy-core-app/target/groupbuy-core-app.jar
java -jar groupbuy-ops/groupbuy-ops-app/target/groupbuy-ops.jar
npm --prefix groupbuy-ops-web run dev
```

打开 Vite 输出的地址登录。前端开发代理默认转发到 `http://127.0.0.1:8092`，可用 `GROUPBUY_OPS_API_TARGET` 覆盖。生产环境通过同源代理将 `/platform/api/**`、`/ops/api/**`、`/merchant/api/**` 和 `/workspace/api/**` 转发到 OPS。前端部署见[运营前端说明](groupbuy-ops-web/README.md#构建与部署)。

上线前需用实际商城验证授权、SKU 复核、支付结果和整团回调，并在目标环境核对迁移及排期任务配置。
