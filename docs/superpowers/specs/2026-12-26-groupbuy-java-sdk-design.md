# 团一团第三批 · Java SDK 与商城标准接入技术设计

**设计稿 1.1　｜　四项技术决策已确认　｜　2026-12-26　｜　目标版本 1.0.0-RC1**

产品、商城开发者、平台研发与测试共用。平台基线为 `groupbuy-market-plus@7651c443`。配套文件为[第三批实施计划](../plans/2026-12-26-groupbuy-java-sdk.md)。

## 1. 交付判断

**用一家普通两人团商城验收。** 商城开发者引入 Starter，配置接入身份、地址和验签密钥，接上授权、店铺、商品、通知四类业务服务，在自己的下单、支付、售后流程中调用 SDK。开发者无需为团一团手写 HTTP 客户端、接收 Controller、协议 DTO、验签算法或响应封装。启用老带新或人群限制时再实现第五类服务。

**已确定的边界**

- 团一团决定拼团资格、活动价格、名额和组队终态。商城掌握员工、商品、库存、支付与履约的权威数据。
- SDK 只做协议适配、本地配置检查、认证验签、有界重试和同步事件分发。商城负责可靠保存、业务幂等、事务、异步执行和跨进程补偿。
- 开放平台首版走 HTTPS。接口密钥、五项服务的 Bearer 凭证和回调签名密钥相互独立。签名密钥先部署后手动启用。开团确定通知地址，参团和已有组队不改目标。
- 一套公开协议支持原生 HTTP、独立 Java 客户端和 Spring Boot Starter。保留自定义地址。SDK 运行时不要求数据库、Redis、MQ、平台开发者登录态或远程启动检查。

### 1.1 已确认的四项技术决策

2026-12-26 确认以下四项设计作为第三批实施和验收依据。实现及验证状态由实施计划单独跟踪。

| 编号 | 已确认的决定 | 验收依据 |
| --- | --- | --- |
| D01 兼容性 | 使用 JDK 17 构建。独立 Java SDK 目标兼容 Java 8、17，Starter 目标覆盖 Spring Boot 2.7、3.4 | 用实际消费工程跑第 2.3 节的组合。未实测的组合不对外宣称支持 |
| D02 交易通知 | SDK 同步分发。商城可靠保存并提交成功，或确认相同事件已可靠接收后，才能返回 success | 事务回滚不得成功应答。重投不能重复履约或退款，见第 6 节 |
| D03 自动重试 | 查询允许有限重试。写操作默认仅发送一次，仅对明确具备幂等条件的操作允许显式开启重试 | 核对实际发送次数、原单号和时间。结果未知按第 4 节补查或核对 |
| D04 标准配置 | 复用五项服务配置，增加配置版本字段，整批保存与版本递增同一事务提交 | 旧版本提交被拒，任一项失败整批回滚。通知目标仍在开团时绑定，见第 7 节 |

### 1.2 交付范围

SDK 先放在拼团项目仓库的 `groupbuy-sdk-java/` 目录，使用独立 Maven 聚合工程，不加入平台运行时依赖。后续按需拆仓。先发布候选版供示例工程和试点使用，第二批苍穹外卖接入后再评估正式版。具体类名、超时数值和管理接口字段按下文方案细化。

| 项目 | 本批交付 | 留给后续 |
| --- | --- | --- |
| SDK | 12 项主动能力、5 类业务服务、6 个标准 HTTP 入口、3 类交易事件 | 内部 MQ、多语言 SDK、消费者组件 |
| 开发者中心 | 标准地址预览、凭证提示、原子保存、导出无密钥配置模板 | 在线调试、真实事件重放、交易全链路查询 |
| 示例与验证 | 本地可重复样例、协议契约测试、隔离环境首团和异常路径 | 真实商城适配和生产运营数据 |
| 业务管理 | 跳转现有商城运营及店铺工作区 | 活动管理、入驻审批、成员管理、凭证签发的 SDK 封装 |

## 2. 架构与依赖

### 2.1 谁调用谁

| 方向 | 入口与职责 | 成功的业务含义 |
| --- | --- | --- |
| 商城 → Core | 商城业务服务调用 `GroupBuyClient`，SDK 校验并使用商城接口密钥发送请求。SSO 和标签也从公开入口进入 | 根据 HTTP 状态、业务码和必要字段共同判定。SDK 调用成功不代表已成团或已发货 |
| OPS → 商城 | 授权核验、店铺资料、SKU 搜索、SKU 复核。Starter 按路由分发给商城实现 | 200 和 `code=0000` 表明查询正常完成，员工仍可能没有权限 |
| Core → 商城 | 用户资格查询使用 GET。交易结果使用带签名的 POST | 资格查询返回直接对象。交易响应 `success` 表示商城已可靠接收 |
| 开发者 → OPS | 开发者登录后在「我的商城 → 管理接入」配置。平台复核权限、目标范围和凭证 | 配置已保存。能否连通及业务能否履约分别验证 |

**隔离原则**　一个客户端实例绑定一个 `mallId`、平台地址和一组凭证。同一商城下可以有多家店铺。首版每个 Starter 接收前缀只绑定一个商城。多商城服务进程可创建多个独立客户端，接收端需使用独立部署或独立受控路由。禁止根据未经认证的正文动态换租户或密钥。

### 2.2 工程拆分

建议 Maven 坐标使用 `top.xiaoming-programming`，根包为 `groupbuy.sdk`。沿用平台组织坐标，仓库及发布命名权在首次发布前核实。所有公开构件同版本。

| 模块 | 直接依赖 | 公开内容 |
| --- | --- | --- |
| `groupbuy-sdk-core` | Java 标准库、Jackson 2 | 不可变请求和结果、协议编解码、错误、时间、金额、脱敏与请求上下文 |
| `groupbuy-sdk-client` | core、Apache HttpClient 5 Classic | 客户端、按操作的重试策略、可替换的 `HttpTransport` |
| `groupbuy-sdk-server` | core | 五类服务接口、原始请求适配、Bearer 验证、通知验签和显式接收结果，无 Spring 依赖 |
| `groupbuy-spring-boot-starter` | client、server、Boot 自动配置，MVC 由宿主提供 | 配置绑定、客户端 Bean、按功能注册路由、启动检查。不覆盖商城全局 MVC 和安全配置 |
| `groupbuy-sdk-example` | Starter、Spring MVC、示例专用 JDBC 和 H2 | 模拟商城、订单和事件持久化、演练脚本。不被正式 SDK 依赖或发布 |

平台不引入 SDK 运行时代码，SDK 也不依赖 `groupbuy-core-*`、`groupbuy-ops-*` 的 JAR。平台内部模型、表和响应码枚举可独立演进。双方共享带版本的脱敏报文及断言，见第 10 节。

### 2.3 兼容性与选型

- **构建与消费分开**。使用 JDK 17 构建，core、client、server 及 Starter 以 Java 8 字节码为兼容目标。示例用 JDK 17。构建时检查依赖字节码，实际用不同 JVM 运行消费工程。未验证前不在门户承诺支持。苍穹外卖的实际环境尚未核实。
- **Starter 首选单构件**。以 Boot 2.7 的公共 API 编译，通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 注册。避免在共享代码里引用 `javax.servlet`、`jakarta.servlet`、校验命名空间和跨版本有签名差异的响应构造方法。兼容测试跑同一个已打包 JAR。若两个版本无法共享，仅拆 Starter 适配层，保留三项纯 Java 构件。
- **兼容性验收矩阵**。独立 client/server 跑 Java 8 与 17。Starter 跑 Boot 2.7.18 + JDK 8、Boot 2.7.12 + JDK 17、Boot 3.4.3 + JDK 17。后两项取平台现有版本作为回归坐标，不表示推荐新商城使用旧版本。WebFlux 和原生镜像不作本批兼容承诺。
- **传输与 JSON**。选可关闭自动重试、重定向的 Apache HttpClient 5，使用独立连接池。备选为商城注入自有 `HttpTransport`，须通过同一套重试与安全测试。Jackson 2 使用 SDK 专属映射器，禁止修改宿主的 ObjectMapper、时区或全局序列化规则。构建锁定依赖版本，避免使用动态版本，发布前验证实际依赖树与宿主 BOM 的组合。

选型参考了[微信支付官方 Java SDK](https://github.com/wechatpay-apiv3/wechatpay-java)对通用协议、业务调用和通知处理的拆分。自动装配机制见 [Spring Boot 2.7 文档](https://docs.spring.io/spring-boot/docs/2.7.18/reference/html/features.html#features.developing-auto-configuration)和 [Spring Boot 3.4 文档](https://docs.spring.io/spring-boot/3.4/reference/features/developing-auto-configuration.html)。重试开关见 [Apache HttpClientBuilder](https://hc.apache.org/httpcomponents-client-5.5.x/current/httpclient5/apidocs/org/apache/hc/client5/http/impl/classic/HttpClientBuilder.html)。这些资料用于核对机制，具体业务协议以本项目为准。

## 3. 客户端设计

### 3.1 对开发者暴露的调用

入口 `GroupBuyClient.builder()` 在构建时校验配置，客户端线程安全，可由应用复用并在关闭时释放自建资源。外部注入的传输由注入方负责关闭。下表采用 `方法(入参) → 成功值` 记法。所有失败统一使用第 4 节的异常模型。

| 编号与能力 | Java 方法 | 现有请求 | 必须保留的契约 |
| --- | --- | --- | --- |
| C01 工作台跳转 | `launch(LaunchRequest) → Launch` | POST `/open/v1/group-buy/shop-sso/launches` | 单店传员工、商城会话、店铺号。商城运营传 `scope=MALL_OPERATIONS` 并省略店铺号。201、0000、有效期 60 秒，完整返回一次性 URL |
| C02 标签目录 | `listTags(TagQuery) → TagPage` | GET `/open/v1/group-buy/audience-tags` | keyword 可选，最多 128 个码点。cursor 原样传递，limit 默认 20、范围 1–100。空列表与末页 null 分开 |
| C03 试算 | `trial(TrialRequest) → Trial` | POST `/index/calc` | 店铺、用户、商品。返回活动、价格档、资格及可参团列表。保留各资格拒绝码 |
| C04 锁单 | `open(OpenRequest)`、`join(JoinRequest)`、`joinByInvite(InviteJoinRequest) → LockedOrder` | POST `/trade/lock_order` | 三种方法都返回相同锁单模型。必传活动、商品、用户、店铺、商城单号。开团附回调，参团附团号或邀请码 |
| C05 付款确认 | `confirmPayment(PaymentRequest) → PaymentResult` | POST `/trade/settle_order` | 店铺、用户、原单号、`outTradeNoPayTime`。不提交实收金额。读取 orderStatus、teamStatus、isComplete、refundRequired |
| C06 订单补查 | `getOrder(OrderQuery) → OrderSnapshot` | GET `/trade/orders/{outTradeNo}?merchantId=…` | 按原单号查询订单、组队、锁价、截止时间和退款状态。锁单补查复用此接口 |
| C07 退单 | `refund(RefundRequest) → RefundResult` | POST `/trade/refund_order` | 原店铺、用户、商城单号。保留 refundCode、refundInfo，区分 success、repeat 等结果。退单成功不代表资金到账 |
| C08 退款回报 | `reportRefund(RefundReport) → void` | POST `/trade/refund_result` | 已退单订单整单退款成功后回报 SUCCEEDED、店铺、原单号、退款单号与 completedAt。允许成功空 data |
| C09 组队进度 | `getTeam(TeamQuery) → TeamProgress` | POST `/trade/team_progress/{teamId}?merchantId=…` | 查询参数携带店铺，无业务请求体。返回团状态、目标、锁单数、付款人数和结束时间 |
| C10 邀请码 | `createInvite(InviteRequest) → Invite` | POST `/trade/invite` | 店铺、团内用户、组队。保留邀请人原始编号及有效期，不自行生成邀请码 |
| C11 免拼余额 | `getSkipBalance(BalanceQuery) → SkipBalance` | GET `/trade/skip_group/balance?userId=…` | 余额按商城和用户统计，区分开关、门槛、余额及下次所需单量 |
| C12 使用免拼 | `useSkip(SkipRequest) → SkipResult` | POST `/trade/skip_group` | 原店铺、用户、原单号。适用条件由平台判断。成功返回原 teamId 和订单状态 4 |

共 12 项能力、14 个公开业务方法。C01 提供 `LaunchRequest.shop(...)` 和 `LaunchRequest.operations(...)`，共用同一发送方法。C04 按场景构造请求，避免开发者混用参数。平台可同时受理一致的团号和邀请码，SDK 两个参团方法各传一种。原生 HTTP 保持不变。

### 3.2 参数与返回值

| 对象 | 编码与校验 |
| --- | --- |
| 身份 | 平台从 `Authorization: Bearer <接口密钥>` 识别商城。商城从业务会话取得用户和店铺，SDK 不接受浏览器传入的服务凭证、来源或渠道覆盖。支持仍有效的历史凭证，不硬编码仅接受新密钥长度 |
| 标识 | `mallId` 按字符串处理，格式 `[a-z0-9][a-z0-9_-]{0,31}`。`externalShopId` 与 `merchantId` 是同一商城店铺号，1–128 个 Unicode 码点，禁首尾空白和控制字符。其他不透明标识不 trim、不改大小写、不转数值 |
| 交易 | `outTradeNo` 匹配 `[A-Za-z0-9][A-Za-z0-9._-]{0,63}`。锁单 userId、goodsId、teamId、inviteId 按当前 Java 校验上限 32。活动和档位为 Long。按单个路径段或查询值做 UTF-8 编码，拒绝路径穿越和拼接任意主机 |
| 开团 | 普通单档可省略 tierId，多档使用试算档位。开团省略 teamId、inviteId 和 notifyConfig。SDK 不提交锁单免拼字段。锁单结果保留 teamId、orderId、tradeOrderStatus、isHeader、originalPrice、deductionPrice、payPrice、payDeadline |
| 金额 | 统一以元为单位，用 BigDecimal 保留十进制。SDK 不重算团价、不用浮点数、不改变舍入。商城叠加券、运费后核对应收与实收。订单查询历史金额字段可空，不用于替商城对账 |
| 时间 | 业务 API 使用 Instant 或带偏移时间，支付时间按毫秒输出 ISO 8601 带偏移文本，拒绝无时区字符串。退款完成时间不得晚于实际提交时间。通知头时间戳单独按 Unix 秒处理。响应以已验证的序列化样本为准，不猜测数值时间单位 |
| 退款 | 新流程只提供整单成功构造器。提供独立历史构造器，持有 refundRequestId 才允许历史 FAILED，且不传退款号和完成时间。SUCCEEDED 包含 outRefundNo 和 completedAt。退款号最长 64。部分退款不冒充整单成功 |
| 演进 | 新增普通字段可忽略。枚举保留原始值并暴露 UNKNOWN。缺少关键标识、无法识别的履约指令或成功响应无法判读时，不得推断支付、退款或履约成功 |

### 3.3 订单状态与控制权

订单 `0` 待付、`1` 已付待团、`2` 退单、`3` 关单、`4` 成团结算完成。组队 `0` 拼团中、`1` 完成、`2` 失败、`3` 完成后有退单。两组状态分开建模。`isComplete=true` 只说明这次付款促成成团，不等于商城取得所有订单的履约许可。

以 A 用户为例。A 锁定商品价 89 元，商城券 5 元、运费 6 元，商城实收 90 元。确认到账后以渠道原付时间上报，不传 89 或 90。A 的状态为 1 时待团，B 付款促成成团。商城收到已验签的履约清单后分别核对 A、B。若 A 已退款，只推进 B。若 A 的付款在关单后才上报且返回 `refundRequired=true`，商城核对原支付记录退款，SDK 不调用支付渠道。

## 4. 失败模型和重试

### 4.1 返回约定

同步成功直接返回领域结果，失败抛出统一基类 `GroupBuyException`。异常包含 `kind、operation、httpStatus、code、safeMessage、requestId、attempts、outcome、nextAction`。输出原始业务码，不把服务端原始正文拼进日志。`requestId` 为 SDK 本地关联号，同一次调用的重试共用，不假定平台已接入链路追踪。

| 情形 | 判定 | 给商城的动作 |
| --- | --- | --- |
| 本地参数、配置缺失、401/E0043 | 参数或配置异常。区分请求未发出与平台明确拒绝 | 修正配置，禁止换单号或循环重试 |
| 0002、E0051、E0056、E0058 等 | 业务明确拒绝 | 返回具体原因。E0051 先核对是否同一交易，E0058 不重试 |
| E0031、E0059、HTTP 503 | 按操作与明确语义区分处理中、资格暂不可用及服务不可用 | E0031 用原订单查询或原参重试。资格不确定不等同于资格不符 |
| 写出后超时、断连、非预期 5xx、成功正文残缺 | 写入结果未知 `UNKNOWN` | 返回原业务标识和 `QUERY_ORDER` 或 `RECONCILE`。查询无结果不等同于支付失败 |
| 网络失败或无效查询响应 | 读取失败，不制造空商品或零余额 | 有界重试耗尽后交调用方降级，不得绕过平台资格判断 |

读取时先看 HTTP、再看业务码及必要字段。普通交易成功为 HTTP 200 且 `code=0000`。C01 为 201。SSO 的 `MALL_LOGIN_INVALID` 与 `SHOP_ACCESS_DENIED` 分别要求重新登录和提示权限不足。不能把 HTTP 200 下的业务拒绝当成功。

### 4.2 控制一次未知写入

以商城订单 `mall-order-001` 为例，商城在请求前持久化订单意图和本次开团地址。若客户端在平台提交后断连，按以下顺序恢复。

| 观测 | 商城动作 | SDK 必须避免 |
| --- | --- | --- |
| 首次锁单没有得到有效响应 | 标为待核实，按原 merchantId 和 outTradeNo 补查 | 将“超时”等同于“未锁单” |
| 原单存在且仍可支付 | 保存原 teamId、orderId、锁价和截止时间，按本地支付唯一性创建或复用支付 | 再开一团、覆盖原地址或重复创建支付 |
| 原单已付、已退、已关闭或已结算 | 按查询结果核对本地状态，已关闭而有付款时核对退款要求 | 仅根据查到订单就允许收款 |
| 补查未找到、仍在处理 | 保留原意图，按限次策略用原编号重试或转商城补偿队列 | 改订单号、改店铺、无上限循环 |

跨进程恢复必须读取商城保存的原意图。SDK 只保证一次方法调用中的重发不更换请求内容。查询接口不一定能返回原始下单意图的全部字段，出现 E0051 不可仅凭单号推断归属。

### 4.3 按动作约束重试

**建议默认值**　连接上限 2 秒，连接池等待 500 毫秒，读超时 5 秒，单次业务调用总预算 8 秒，最多 2 次尝试，退避随机 100–300 毫秒。每次尝试受剩余预算限制，计入排队与退避，超时主动取消底层请求。关闭客户端隐式重试、跳转及 Cookie。客户端响应上限建议 2 MiB，读取时限流，超限不得截断后解析。

| 能力 | 默认行为 | 保护条件 |
| --- | --- | --- |
| C02、C03、C06、C09、C11 | 对连接中断、读超时或 502/503/504 最多再查 1 次 | C03 和 C09 即使是 POST 仍按只读语义处理。明确业务拒绝不重试 |
| C04 | 保持原参，默认一次。允许显式开启 1 次安全重试 | 只处理可恢复传输故障或 E0031，复用首发完整请求及回调地址。E0051 停止。仅可支付状态才可创建支付 |
| C05、C08 | 同一已核实结果，默认一次，允许显式开启 1 次重发 | 保留原付款时间、退款号、完成时间和状态。不生成新标识。最终未知必须补查 |
| C01、C07、C10、C12 | 不自动重发 | 跳转凭证由员工重新申请。退单和免拼优先查原单。邀请由业务方确认后按原用户重取 |

只有 SDK 的操作策略能决定重试。商城已有统一重试层时将 SDK 尝试次数设为 1，防止次数相乘。中断立即停止并恢复线程中断标记。超出本次调用的补偿、补报窗口及告警由商城维护。

## 5. 商城接收端与 Starter

### 5.1 标准路径和业务接口

下表路径均相对商城公网基础地址。假设 `https://api.example.com/groupbuy` 由网关转至应用的 `/groupbuy`，部署者若改写路径，应分别填写公网地址和本地映射前缀。

| 编号与标准路由 | 商城实现的接口与方法 | 成功响应 | 现有发送方约束 |
| --- | --- | --- | --- |
| S01 POST `/shop/authorize` | `AuthorizationProvider.verifyShop`、`verifyOperations` | 200，统一信封，分开返回单店或商城运营决策 | OPS，响应上限 16 KiB |
| S02 POST `/shop/profile` | `ShopDirectoryProvider.findShops` | 200，统一信封，data.items | OPS，最多 100 店，128 KiB |
| S03 POST `/sku/search` | `SkuProvider.search` | 200，统一信封，items、nextCursor | OPS，1–100 条，512 KiB |
| S04 POST `/sku/verify` | `SkuProvider.verify` | 200，统一信封，资格、变更时间和商品列表 | OPS，一店 1–100 个不同 SKU，512 KiB |
| S05 GET `/customer/eligibility?userId=…` | `CustomerEligibilityProvider.find` | 200，**直接返回 JSON 对象**，不套 data | Core，512 KiB，总超时 2 秒 |
| S06 POST `/trade/notify` | `TradeNotificationHandler` 按三种事件调用不同方法 | 通过可靠接收判定后返回 HTTP 200、纯文本 `success` | Core，单次总超时 20 秒，确认体小于 256 字节 |

**查询服务有两种不同的成功结构。** S01–S04 使用 `{"code":"0000","info":"成功","data":{…}}`。S05 正确结果例如 `{"accountCreatedAt":"2026-12-01T09:00:00+08:00","completedOrderCount":0,"audienceTagIds":[]}`。S06 不能被商城统一响应拦截器包装成 JSON 或带引号的字符串。

S01–S04 的平台网关连接超时 1.5 秒、读取超时 2 秒。建议将商城查询处理预算控制在 1 秒内，通知可靠接收预算控制在 3 秒内，实际限时由商城设置到数据库和下游调用。SDK 不异步中断一个正在提交的业务事务。

### 5.2 服务端调用约定

实现方只需返回业务对象或 `Receipt`。非 Spring 宿主使用 `GroupBuyReceiver.handle(InboundRequest) → OutboundResponse`，保留方法、相对路径、原始请求头、查询参数和原始字节。禁止根据网络输入指定处理类或路由目标。

| 接口方法与输入 | 结果及重要校验 |
| --- | --- |
| `verifyShop(ShopGrantQuery) → ShopGrant` | 输入 mallId、operatorId、mallSessionId、externalShopId。ALLOWED 返回 VIEW/MANAGE、permissionVersion、ACTIVE/SUSPENDED、shopEligibilityVersion、shopName。每次实时查询。登录失效和无权限以 LOGIN_INVALID、SHOP_ACCESS_DENIED 正常返回 |
| `verifyOperations(OperationsGrantQuery) → OperationsGrant` | scope=MALL_OPERATIONS，不能带店铺编号。ALLOWED 返回 permissionVersion，不得附单店权限、店名和资格。缺少 scope 且有店铺号按单店处理，矛盾或未知组合拒绝 |
| `findShops(ShopBatchQuery) → ShopBatch` | 输入 mallId 和 externalShopIds。响应只包含请求集内唯一店铺，店名 1–128 个码点，附 ACTIVE/SUSPENDED。不把查库失败伪装成空列表 |
| `search(SkuSearchQuery) → SkuPage` | 店铺、可空 keyword 和 cursor、limit。关键词最长 64，游标最长 256。无匹配为 []，末页 nextCursor=null。仅返回 SELLABLE，SKU 在页面内唯一 |
| `verify(SkuVerifyQuery) → SkuVerification` | 必含 shopEligibility、shopEligibilityChangedAt 及 items。状态可为 SELLABLE、OFF_SHELF、NOT_FOUND、OUT_OF_SCOPE、RETRY。缺失项平台按 RETRY 看待。可附允许玩法、最低折扣比例和最高优惠额，保留缺失与空数组的差异 |
| `find(CustomerQuery) → CustomerProfile` | 按本地绑定商城和 userId 读取。账号时间为带偏移时间，完成订单数是非负整数，标签 ID 数组大小写敏感。零笔不等于没提供。[] 表示确定未命中，null 或缺失表示不可确认 |
| `onTeamCompleted(TeamCompleted)`、`onTeamTimeout(TeamTimeout)`、`onOrderCloseRequired(OrderCloseRequired)` | 分别返回 Receipt。三个处理方法必须完整，无默认成功分支。同步返回只对可靠接收负责 |

商品编号使用 `[A-Za-z0-9][A-Za-z0-9._-]{0,31}`。可售商品须有名称和原价，原价 0.01–999999.99 元，最多两位小数。可选规格和 HTTPS 图片按原协议校验。资格标签使用 `[A-Za-z0-9][A-Za-z0-9._:-]{0,63}`。SDK 只验证结构和范围。活动是否启用老带新、标签命中和优惠门槛由平台判断。

**认证先于业务分发。** S01–S04 校验签约服务的 Bearer（如已启用），再核对正文 mallId。S05 请求只有 userId，必须从受控路径绑定的配置识别商城，不能从缺失的 mallId 或同名用户猜测。关闭 Bearer 不代表已认证，商城需由网关限制调用来源，尤其不得将资格查询直接作为无保护公网接口。凭证不合格返回 401，归属冲突 403，参数错误 400，查询不可用返回 503。员工登录失效是授权决策，和调用凭证无效分开处理。

### 5.3 三种部署方式

| 部署 | 开启能力 | 商城开发者需要实现 |
| --- | --- | --- |
| 单体商城 | 一个 Starter，同一进程启用 client 和所需 receiver 入口 | 普通团四类服务，涉及资格的活动再接第五类。商家前端只调自己的商城后端 |
| 多服务商城 | 订单服务启用调用和通知，商品服务启用 S03、S04，权限服务启用 S01、S02，用户服务按需启用 S05 | 各自持有所需凭证，配置自定义地址或由网关统一转发。仅调用进程需要平台接口密钥 |
| 非 Spring 的 Java 商城 | 单独依赖 client 或 server，按宿主框架接入原始字节和响应接口 | 自行绑定路由与响应，复用相同模型、验签和异常规则。禁止将业务框架的全局包装再套到 S05 或 S06 上 |

### 5.4 自动装配及配置样例

建议使用前缀 `groupbuy`。以下示例启用普通团的五个必需入口（四个查询和一个交易通知）。所有示例变量均由商城安全注入。若商城配置了全局 Bearer，必须另外提供对应接口的凭证。

```yaml
groupbuy:
  enabled: true
  mall-id: "1000000001"
  client:
    enabled: true
    platform-base-url: "https://open.example.com"
    api-key: "${GROUPBUY_API_KEY}"
    read-attempts: 2
    write-attempts: 1
  receiver:
    enabled: true
    path-prefix: "/groupbuy"
    public-base-url: "https://api.example.com/groupbuy"
    enabled-endpoints: [shop-auth, shop-profile, sku-search, sku-verify, trade-notify]
    global-bearer: true
    credentials:
      shop-auth: "${MALL_AUTH_TOKEN}"
      shop-profile: "${MALL_PROFILE_TOKEN}"
      sku-search: "${MALL_SEARCH_TOKEN}"
      sku-verify: "${MALL_VERIFY_TOKEN}"
    webhook:
      verification-keys: ["${GROUPBUY_WEBHOOK_KEY}"]
      max-clock-skew-seconds: 300
```

- **最少暴露**。未配置 `groupbuy.enabled=true` 时不注册入口。启用后 client 默认开启，receiver 默认关闭。启用 receiver 时须显式列出服务，列表为空、同一路径冲突、未知服务名、缺少必需实现或多个未指定首选实现都在启动时报出配置路径。未启用服务返回 404，不注册占位响应。禁用接收端时不要求存在 Spring MVC。
- **微服务拆分**。允许仅 client、仅 receiver、两者共存。商品中心只启用两个 SKU 入口，订单中心启用通知。纯客户端开团需要显式配置 `client.callback-url` 或传入受信任的开团地址。纯接收进程不要求商城接口密钥。配置自检明确区分“本进程缺失依赖”和“商城整体未获验证”。
- **路径优先级**。本地用 `receiver.path-prefix` 加标准后缀，允许 `receiver.paths.<endpoint>` 显式替换相对路径。开团使用受信任的单次覆盖、`client.callback-url`、`receiver.public-base-url` 拼标准通知后缀，依次优先。若网关没有将标准公网地址映射到自定义本地路径，必须显式给出公网回调 URL。只允许商城后端配置的目标，禁止把消费者提供的 URL 透传给平台。若均未提供，SDK 本地报错。原生协议的登记地址回退能力不变。
- **按接口鉴权**。查询路由生效值为 `global-bearer OR bearer-enabled.<endpoint>`。关闭全局时各路保留自身开关。全局和单项均未指定时默认关闭。每路只接受自己的凭证，配置值为原始令牌，不包含 Bearer 前缀。配置端点键固定为 shop-auth、shop-profile、sku-search、sku-verify、customer-eligibility、trade-notify，依次对应 S01 至 S06。S06 独立使用 HMAC，不跟随全局 Bearer。自定义网关如另有鉴权必须保证平台可按既有协议投递。
- **启动和覆盖**。`@ConditionalOnMissingBean` 允许覆盖传输、时钟和密钥提供器。请求映射限定在 SDK 自有路由，禁用重复 Controller。禁止屏蔽商城现有安全链，文档说明如何仅放行 SDK 接口进入专有校验。提示拦截器不要重写回调正文和应答。优先在网关限制请求体，应用接收时也按流限长，建议查询 256 KiB、通知 1 MiB，需以最大合法团规模校准。声明长度超限或分块越限均返回 413。
- **不依赖远程启动**。检查 URI、配置、密钥格式、Bean 和路径。默认配置变更通过商城滚动发布生效，动态密钥源只读不可变快照。单次请求捕获一次。自检不联系平台、不自动签发、不覆盖商城配置，也不声称端到端可用。

## 6. 通知验签、应答与事务

### 6.1 验签顺序

1. 在解析 JSON、解压改写或日志记录前获取原始字节。只接收支持的请求方法及内容类型，拒绝缺失、重复或格式错误的关键头。网关必须保留原文。
2. 从绑定的本地商城配置读取验签密钥。校验 `X-GroupBuy-Timestamp` 为 Unix 秒，按本地时钟计算绝对偏差。默认建议 ±300 秒，含边界，允许显式调整。此值和付款补报窗口无关。
3. 对 Base64 解码后的密钥使用 HMAC-SHA256。输入为头中原始时间戳文本的 UTF-8 字节、单个 `0x0A` 和未改写正文。将 `X-GroupBuy-Signature` 的 64 位十六进制解码后用安全比较函数核对。拒绝无匹配签名。新密钥解码后 32 字节，兼容历史至少 32 字节配置。
4. 验签通过后解析字段，核对正文 mallId、事件头 `X-GroupBuy-Event-Id` 与正文 eventId。核对必需的店铺、组队、订单标识和事件类型。商城业务服务继续校验实际店铺、订单归属及本地状态。
5. 同步调用指定方法，在商城提交接收事务后依据返回值应答。SDK 自己不打开商城事务，不在后台线程排队后提前应答。若宿主把事务放在 Controller 外层，须保证提交发生在写回成功响应之前。

生成新密钥期间，商城先在全部接收端配置当前和待启用两把密钥。第一批的负责人或 `WEBHOOK_KEY` 成员确认部署后手动启用。切换前发出的请求仍允许旧签名。后续重试以新签名发送，事件编号不变。确认旧请求处理完毕后撤除旧密钥。SDK 永远不接触平台主密钥或开发者管理令牌。

### 6.2 事件语义

| 事件 | 关键内容 | 商城处理和验收点 |
| --- | --- | --- |
| `TEAM_COMPLETED` | eventId、mallId、merchantId、activityId、teamId、outTradeNos。虚拟成团附 completionMode=VIRTUAL、realPaidCount、virtualFilledCount | 仅依照清单推进真实订单，逐单校验当前可履约状态。已退款、退款中和已关闭订单跳过，不影响其他团员 |
| `TEAM_TIMEOUT` | 同一团的 outTradeNos | 逐笔核实渠道状态，未付款关单、已付款退款。支付结果不确定保留待核对任务。不得把整团统一按已付款处理 |
| `ORDER_CLOSE_REQUIRED` | orderId 和单个 outTradeNo | 只处理虚拟成团中未进入履约清单的订单，不能关闭整团。迟到付款仍按原支付核对 |
| 未识别事件 | 新枚举或缺少必要的履约语义 | 不触发会改变订单的处理器。返回非成功并告警。历史枚举不据此新增首版业务事件 |

### 6.3 应答矩阵

| 结果 | SDK 应答 | 平台或商城下一步 |
| --- | --- | --- |
| `Receipt.ACCEPTED` | 200，text/plain，`success` | 接收事务已提交，商城继续执行业务任务 |
| `Receipt.DUPLICATE` | 同上 | 原事件已可靠保存且内容一致。可补跑本地未完成任务，不重复执行业务副作用 |
| `Receipt.RETRY`、处理器异常、返回 null、事务失败 | 503，简短非成功正文 | 平台按原机制补偿。SDK 不吞异常后返回成功 |
| 签名不符、过期或缺失 | 401 | 同步记录脱敏原因，不调用业务服务 |
| 已验签但商城归属不符 | 403 | 拒绝并告警，禁止跨商城分发 |
| 消息格式错误、未知事件、同 ID 不同正文 | 400、422 或 409 | 分别记录原因。商城可用 `Receipt.CONFLICT` 表示内容冲突，不确认成功 |

平台按 HTTP 2xx 且应答为 success 判定接收，最多自动投递 5 次。前四次失败后分别至少等待 30 秒、2 分钟、5 分钟、15 分钟，不保证严格到达时刻。超过自动投递次数交平台运营核对。签名时间窗口只限制单次请求，不能替代事件去重。

### 6.4 商城参考实现与故障恢复

下面两张表仅属于示例工程。正式 SDK 不建表、不绑定 ORM，商城可复用已有事件收件箱和可靠任务机制。

| 示例记录 | 唯一性和字段 | 事务边界 |
| --- | --- | --- |
| `example_receipt` | 主键 (mall_id,event_id)，另存 merchant_id、type、team_id、payload_digest、received_at。标识按原值区分大小写 | 校验归属后尝试插入，同一事务登记逐单任务。冲突时确认已有提交和原始正文摘要，禁止先查后写造成双接收 |
| `example_action` | 主键 (mall_id,event_id,out_trade_no)，含动作、状态、尝试数、下次执行时间、最后失败原因 | 任务按订单状态条件推进。资金退款复用原退款业务号，履约复用商城原防重键。同一订单不同事件也须防重 |

**示例时序**　接收事务写入事件和两笔订单任务 → 提交 → 返回 ACCEPTED → SDK 回 success → 商城工作线程逐单执行。接收后进程退出时，重启扫描待办继续。第一笔完成、第二笔失败时只补第二笔。外部退款返回不明先按退款单号核对渠道，再决定是否重发。不得依赖数据库事务覆盖远程支付系统。

**两个易错场景**

- 商城提交后响应丢失。平台以同一 eventId 和原正文重发，签名时间可能改变。商城确认相同记录已提交后返回 DUPLICATE。事件唯一键不含时间戳或签名。
- 退单先完成，成团通知后到。不得根据历史事件覆盖当前状态。商城以原订单状态条件更新，跳过不可履约订单。接收成功并不允许重复发货。对同一 ID 但业务正文变化的消息记录冲突，单独核对。

## 7. 开发者中心标准配置

### 7.1 交互和保存边界

开发者在「我的商城 → 管理接入 → 商城服务」选择「使用标准路径」。输入商城公网服务基础地址，默认生成 S01–S04，按需勾选 S05。可以统一开启 Bearer，但每路凭证仍由商城分别提供。页面逐行显示原地址、新地址、允许范围、凭证动作、有效认证状态，不显示历史令牌。S06 单独展示为“SDK 开团时携带”，不作为第六个查询地址保存。

**标准配置是批量填写工具**。最终仍写原来的五项配置与全局开关，和自定义模式读写同一份数据。模式切换本身不写库。未勾选 S05 表示保持已有资格配置，不能静默删除。修改一个地址可继续使用现有单项编辑。若既有全局 Bearer 已开启，向导不主动关闭。全局关闭操作保留在原有独立面板，展示影响后由开发者自行确认。

| 输入与检查 | 建议契约 |
| --- | --- |
| 基础地址 | 必须为绝对 HTTPS，含合法主机和端口。拒绝用户信息、查询、片段、控制字符、反斜杠、双斜杠路径、点段及其编码变体。标准模式路径仅接受 ASCII 字母、数字、点、下划线、短横线和分段斜杠。特殊路径继续走自定义模式 |
| 地址生成 | 保留既有路径前缀，仅移除末尾分隔斜杠，再拼标准后缀。禁止用可丢弃前缀的绝对路径解析。S01–S05 完整地址各 ≤1024 字符。S06 ≤2048。标准协议命名 `v1`，SDK、OPS、前端共享固定向量 |
| 允许列表 | S01 复用 `GROUPBUY_SHOP_SSO_VERIFICATION_ALLOWED_URLS`，S02 复用 `GROUPBUY_MALL_SHOP_DIRECTORY_ALLOWED_URLS`，S03/S04 复用 `GROUPBUY_SHOP_SKU_ALLOWED_URLS`，均匹配完整 URL。S05 使用 `GROUPBUY_MALL_CUSTOMER_PROFILE_ALLOWED_URLS`，按 `mallId=完整URL` 校验 |
| 能确认的范围 | OPS 只报告当前实例的本地策略，不回传允许列表明细，不发网络请求。S05 必须另核对 Core 同一配置和加密密钥。S06 单独沿用现有回调地址和发送时的网络目标校验。预览通过不等于连通或验签成功 |
| 凭证 | 每路可选保留或替换。仅同地址且已有凭证可保留。更换地址后旧凭证不可复用。有效 Bearer 开启须有可用凭证，关闭时可不填，换址未填则清除原绑定。新令牌 32–512 字符，按现有 Bearer 格式校验。全局开启不等于共用一枚令牌 |

页面只为有 `CONFIGURATION` 权限的成员和负责人提供预览及保存。`CREDENTIAL`、`WEBHOOK_KEY`、`INTEGRATION`、`LOGS` 都不能替代它。配置模板仅输出商城编号、地址、启用能力、开关及环境变量名，禁止回显密文、令牌、签名密钥或开发者会话。用户切换商城、关闭窗口或离开页面时清除输入中的秘密。

### 7.2 新增管理接口建议

以下均为 OPS 开发者接口，基础路径 `/merchant/api/v1/developer-malls/{mallId}/sdk-configuration`。继承开发者会话、外部商城范围、统一响应和 `Cache-Control: no-store`。SDK 不调用这些管理接口。

| 请求 | 输入 | 返回与副作用 |
| --- | --- | --- |
| GET 基础路径 | 无 | 一致快照，含 revision、globalEnabled、五项现有地址、独立开关、是否有凭证。无密钥 |
| POST `/preview` | version、revision、baseUrl、includeCustomer、enableGlobalBearer、各路 bearerEnabled 和凭证动作 | 服务端计算预计地址和校验结果。预览不接收明文，返回可保存性、受影响项、需补充凭证的项目、S06 建议值。无持久化或远程调用 |
| PUT 基础路径 | 同一草案加按端点键提交的替换凭证 | 重新校验并原子保存。返回新 revision、脱敏快照和无凭证 SDK 模板。任一项失败全部回滚 |

**预览请求示例**　使用已有全局策略，刚接入的商城只对授权接口启用 Bearer。`REPLACE` 表示保存时会提交新令牌，`AUTO` 表示按同址保留、换址清除的规则处理。

```json
{
  "version": "v1",
  "revision": "7",
  "baseUrl": "https://api.example.com/groupbuy",
  "includeCustomer": false,
  "enableGlobalBearer": false,
  "endpoints": {
    "shop-auth":    { "bearerEnabled": true,  "credentialAction": "REPLACE" },
    "shop-profile": { "bearerEnabled": false, "credentialAction": "AUTO" },
    "sku-search":   { "bearerEnabled": false, "credentialAction": "AUTO" },
    "sku-verify":   { "bearerEnabled": false, "credentialAction": "AUTO" }
  }
}
```

`version` 只接受 v1。`revision` 使用非负十进制字符串，在服务端检查 Long 范围。`enableGlobalBearer=true` 表示请求开启，false 表示保留当前全局值，不表示关闭。已有单项开关默认按快照带回，用户明确变更才改动。endpoints 必须与所选能力严格匹配。PUT 的 `credentials` 键集合必须与 REPLACE 完全相同，不接受未选服务、旧 SKU 共享字段和任何任意 URL 覆盖。

预览以 `data.items[]` 返回 `endpoint、currentUrl、proposedUrl、allowed、effectiveBearer、credentialAction、issues[]`，以及顶层 `canApply、revision、suggestedCallbackUrl`。选中项未批准、换址缺凭证或未选的已有 S05 会导致开启全局认证失败时，指出确切项目并阻止提交。REPLACE 预览只说明保存时必须填写，提交仍需验证实际令牌。成功保存后重读权威状态。拒绝越权用 E2003，非法输入用 E2001，过期版本或签发预留冲突用 E2005。超时、断连或已知 E2007 都先重读，禁止自动重交旧草案。

**结果示例**　若复核地址未批准，预览仍然以正常的查询结果返回，页面显示下面的失败项。此时 PUT 即使绕过前端发起，也必须拒绝并保持原配置。此处只展示一行，真实响应列出所有候选项。

```json
{
  "code": "0000",
  "info": "成功",
  "data": {
    "revision": "7",
    "canApply": false,
    "suggestedCallbackUrl": "https://api.example.com/groupbuy/trade/notify",
    "items": [{
      "endpoint": "sku-verify",
      "currentUrl": null,
      "proposedUrl": "https://api.example.com/groupbuy/sku/verify",
      "allowed": false,
      "effectiveBearer": false,
      "credentialAction": "AUTO",
      "issues": ["URL_NOT_ALLOWED"]
    }]
  }
}
```

预览可返回 URL_NOT_ALLOWED、INVALID_URL、CREDENTIAL_REQUIRED、GLOBAL_CREDENTIAL_MISSING。只暴露申请人自己提交的地址和业务提示，不回显平台配置。PUT 成功后返回 `revision`、`globalEnabled`、`items` 和 `template`。其中 items 保留生效 URL、开关和是否有凭证，template 只含变量占位符。

### 7.3 并发、事务与数据迁移

为 `ops_developer_mall` 增加 `service_config_revision BIGINT NOT NULL DEFAULT 0`。原因是只比较地址与“已配置凭证”无法发现同址凭证轮换。使用商城主键定位，不新建地址表或重复存储明文。具体变更清单在计划 P07。

1. 快照、预览与写入复用 `DeveloperMallRepository.withLockedMall` 的短事务、商城行锁及凭证预留互斥，锁内复核当前会话的成员权限。禁止在锁内访问外部商城。
2. 读取当前版本与全部有效配置。预览和保存都比较 revision。冲突请刷新。调用共享地址校验器，复用 `MallEndpointBearerChange.resolve` 计算凭证行为。只校验受影响范围，但开启全局开关时必须检查全部已登记接口。
3. 一次调用已有包内保存能力，依次写 S01、S02、S03/S04 成对配置、可选 S05。使用独立 SKU 凭证参数。最后按最终状态校验并开启全局 Bearer。任何异常均抛出使外层事务回滚。
4. 在相同事务内按 mall_id 和预期 revision 条件递增一次，影响行数须为 1。已有五类外部单项 PUT 也要在原有行锁内推进版本，含只改凭证的情况。批量编排复用包内方法，避免递增多次。内部平台入口不读取外部开发者版本。
5. 已有单项 API 兼容无版本调用，其成功写入会令旧向导失效。该设计防止旧向导覆盖新配置，不承诺消除两个旧客户端之间原有的先后覆盖。先部署所有会推进版本的后端，再在前端开放批量操作。

示例：甲、乙均打开版本 7。甲在单项页面轮换搜索凭证，版本变为 8。乙保存旧向导时返回 E2005，其他四项没有写入。乙重读后再保存，复核地址若未获批准，界面明确提示 S04，版本仍为 8。

## 8. 示例工程与首团验收

示例工程提供两个独立运行入口。`offline` 是默认模式，使用隔离的协议模拟端和两名测试用户，不访问真实平台、资金渠道或物流。`integration` 需要显式提供隔离环境的商城配置、平台地址及公网可达的 HTTPS 回调目标，缺少时停止演练，不回退到生产。演练数据按运行编号隔离，脚本只清理本次生成的数据。

**第一笔订单的完整顺序**

1. 店员以已登录会话申请跳转，商城核验员工、店铺资格和版本。店员在现有工作区选择 TEA-001 并发布 2 人普通团。示例不伪造实际平台上的发布成功。
2. 商城试算后创建本地待确认订单及稳定单号。锁单成功保存拼团订单号、组队号、商品价、截止时间。锁单不明时先补查，未确认可付前不创建支付。
3. A、B 分别核对付款，A 等待成团。B 用不同单号和同一团号参团，按自己的付款时间确认。模拟支付仅更新本地测试账本。
4. 接收真实或模拟成团事件，检查归属、事务落库、重复投递和两笔履约任务。再演练超时、退款成功回报与订单补查。输出按商城订单号、团号、事件号关联的脱敏证据。

| 验收编号 | 输入或故障 | 必须观察到的结果 |
| --- | --- | --- |
| A01 最小接入 | 空白 Spring MVC 商城、四类实现、禁用用户资格 | 不写协议 Controller 或 DTO，普通团可走通。S05 无路由 |
| A02 支付与重试 | 89 元商品、90 元实收。锁单写入后断网 | 原单号可恢复同一团，重复付款确认只计一次，消息没有实收金额字段 |
| A03 接收可靠性 | 首次事务回滚，再次提交后丢失应答，再重发 | 503 → 提交但响应丢失 → 200 success。仅一条成功接收记录，每笔订单一个有效动作 |
| A04 异常订单 | 一笔已支付、一笔未支付的超时团。关单后迟到支付 | 分别退款和关单。迟到付款按原支付核对，退款单不会重复生成 |
| A05 虚拟成团与乱序 | 两笔实付补一个虚拟名额，余单关单先到，清单中一笔已退款 | 余单独立处理。只履约仍有效的真实订单，不产生虚拟订单 |
| A06 安全 | 签名轮换、正文空格变化、事件头不一致、跨商城、过期或未知事件 | 新旧过渡符合第 6 节。非法请求不进入业务处理，不返回成功 |
| A07 标准配置 | 一项未批准、已有 S05 未勾选、换址缺凭证、旧页并发、权限被收回 | 准确指出失败项，配置全部保留。重新授权刷新后能成功一次保存 |
| A08 扩展玩法 | 人群标签缺失、空数组、零笔订单、邀请和付款后免拼重放 | 保留三种资格语义。复用原始邀请人标识，免拼机会仅扣一次 |
| A09 兼容性 | 独立客户端、两代 Boot 宿主、定制路径、只部署商品服务 | 同一批报文结果一致。依赖清单不带平台业务 JAR、数据库或消息客户端 |
| A10 配置与回滚 | 旧商城切换基础地址，还有旧团正在投递 | 新团使用新地址，原团仍送原地址。切回自定义配置不丢原凭证和在途任务 |

## 9. 可观测性、发布和回滚

- 日志记录动作、耗时、尝试数、SDK 版本、业务码和必要的商城、订单、组队、事件标识。提供 `SdkObserver` 扩展，默认不引入监控系统。指标按操作、结果、错误类别聚合，禁止将用户编号、订单号作为指标维度。
- 禁止打印 Authorization、令牌、签名、一次性跳转地址、用户资料、完整请求响应或含敏感参数的 URL。示例和测试只使用临时密钥。接收失败、验签失败、重复事件、冲突和商城本地任务积压分别计数。
- 平台运维负责允许列表、投递失败、签名配置和回调补偿。商城负责接收端可用性、任务积压、退款与履约。SDK 可观测到发送和接收，无法证明资金到账。排查时先按 mallId、outTradeNo、teamId、eventId 关联。
- 发布顺序为加法迁移 → OPS 全实例版本推进 → 门户和开发者中心 → 候选构件及样例 → 隔离商城灰度。SDK 的兼容测试和打包可提前完成。发布门槛为第 8 节证据齐全、保留原生 HTTP 和自定义入口、无敏感数据泄露、版本与回滚说明完整。
- 回滚时先隐藏批量入口，继续用单项配置。保留版本列和已写配置，禁止直接删除列。地址写入会真实改变五项配置，切换前由商城留存旧地址和凭证来源。恢复地址时按现行规则重新提供相应凭证。需要回退 SDK 时保留旧通知路径、尚在使用的验签密钥和可靠任务处理能力，直至所有绑定该目标的组队和待补偿通知完成核对。不可仅按 22 分 30 秒自动重试间隔移除旧路径。
- RC1 仅证明约定组合与隔离场景。在苍穹外卖真实接入中记录需要手写的协议代码量、首团联调障碍、重试恢复情况和接入前后差异，再决定是否冻结 1.0.0 公共 API。候选仓库、正式发布地址与凭证由仓库所有者确认，评审不等于授权发布。

## 10. 可复核的协议基线

| 范围 | 代码和资料 |
| --- | --- |
| 接入、凭证与回调 | [Core README](../../../groupbuy-core/README.md)、[OPS README](../../../groupbuy-ops/README.md)、[商城接入文档](../../../groupbuy-ops-web/src/views/portal/PortalDocs.vue) |
| 授权与选品 | [工作区协议](../../shop-sso-authorization-protocol.md)、[商品契约](../../mall-sku-service-contract.md)、OPS 的 MallShopAuthorizationGateway、MallShopDirectoryGateway、MallSkuResponseReader |
| 交易 | Core 的 ShopSsoLaunchController、MallAudienceTagQueryController、IndexController、TradeController、SkipGroupController、MallTradeNotificationController。[前端报文示例](../../../groupbuy-ops-web/src/views/portal/trade-examples.ts) |
| 通知 | [发送网关](../../../groupbuy-core/groupbuy-core-infrastructure/src/main/java/groupbuy/market/plus/infrastructure/gateway/MallWebhookGateway.java)、[独立验签样例](../../../groupbuy-ops-web/src/views/portal/verify-notification.mjs)、MallTradeNotificationService |
| 接入配置 | [现有前端 API](../../../groupbuy-ops-web/src/api/mall-services.ts)、[初始化 SQL](../../../db/init.sql)、DeveloperMallRepository、MallEndpointBearerChange、四项 ConfigurationStore 和 CustomerProfileConfigurationReader |

**契约交接**　平台仓库维护 `contracts/groupbuy/v1` 的权威脱敏样本，SDK 工程测试直接读取同仓库唯一版本，独立交付时复制带校验清单的样本，构建不依赖在线拉取。样本描述 HTTP 方法、相对路径、查询、正文原始字节、响应和必须断言的语义。平台测试先以真实控制器或网关验证，SDK 对同一份样本双向验证。升级显式更新清单和变更说明。模拟平台与 SDK 不得共用同一套编解码实现作为唯一判据。
