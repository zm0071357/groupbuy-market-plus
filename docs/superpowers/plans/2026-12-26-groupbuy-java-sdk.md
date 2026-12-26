# 团一团第三批 · Java SDK 与商城标准接入实施计划

> **执行说明**　进入开发阶段后使用 `executing-plans` 逐项推进。复选框代表待执行步骤。未获用户明确授权不分派子代理，不推送远端，不发布构件。

**目标**　让一家使用 Spring MVC 的外部商城通过 Starter 接通两人团。商城只实现业务查询、订单衔接和可靠接收，不需要手写协议层。

**架构**　SDK 放在拼团仓库的 `groupbuy-sdk-java/` 独立 Maven 工程中，交付四个可消费模块和一个运行样例。平台仓库负责契约样本、开发者中心批量配置和使用文档。以同一份报文清单、同一组业务验收场景交接。

**技术栈**　Maven、JDK 17 构建，Java 8 字节码为兼容目标，Jackson 2、Apache HttpClient 5、Spring MVC。平台沿用当前 Core、OPS、Vue 3 和 MyBatis 工程，数据迁移面向 MySQL 8。

**规格**　[详细技术设计](../specs/2026-12-26-groupbuy-java-sdk-design.md)。平台基线 `7651c443`。C01–C12、S01–S06、A01–A10 以设计稿为准。

## 已确认决策与验证任务

2026-12-26 已确认技术设计第 1.1 节的四项决策。以下任务均待实施，完成后以测试证据更新状态。

| 决策 | 对应任务 | 必需证据 |
| --- | --- | --- |
| D01 Java 与 Starter 兼容性 | P02、P09、P13 | Java 8、17 及两代 Boot 消费工程的构建、启动和调用报告 |
| D02 交易通知可靠接收 | P08、P12、P13 | 事务回滚、应答丢失、重复投递和业务动作记录 |
| D03 限定自动重试 | P02–P05、P12 | 查询重试上限、写入默认一次、显式幂等重试及原单恢复记录 |
| D04 标准配置版本与事务 | P07、P10、P11、P13 | 版本冲突、同址换密钥、整批回滚和在途通知目标不变的验证记录 |

## 实施记录（2026-12-26）

- SDK 改为与平台同仓，根目录为 `groupbuy-sdk-java/`，独立 Maven 构建。平台和 SDK 共用一套测试契约，不复制另一套样本。
- 已执行本地构建、目标 JVM 消费、隔离 MySQL 迁移、模拟接口浏览器操作及本地 HTTP 首团。下列任务以实际代码和[验收记录](../../../groupbuy-sdk-java/docs/integration-checklist.md)为准。尚未完成第三方测试商城联调或远程发布。
- P09 的两个 MVC 消费工程复用 `compatibility/mvc-tests`，防止兼容性断言分叉。P08 中验签和分发的专项断言集中在 NotificationDispatcherTest。P13 以同一个提交追踪平台与 SDK。

## 全局约束

- 只开发第三批，先用独立最小样例验证。苍穹外卖留给第二批，不在本批改造。正式 SDK 禁止依赖示例、平台内部 JAR、数据库、Redis 或 MQ。
- 开放平台走 HTTPS。原生 HTTP、原有单项配置和内部平台继续可用。交易、退款、通知事件和原有权限语义保持不变。
- 先冻结协议样本，再实现调用与接收。实现顺序可沿依赖关系调整，不以本计划为建库、建分支、上线或运行真实交易的授权。
- 用户确认开发后，按仓库分支规范确定各自基线，分别读取两边根目录和模块规范。代码按业务点拆分提交。迁移及其兼容写入逻辑同批审查。
- 每个任务先编写失败断言，再实现、复测、检查暂存内容并独立提交。以实际执行数和业务可观察结果验收，编译通过不视为已联调。

## 审查重点

1. 锁单返回丢失时禁止生成新订单或制造第二笔支付。由 P03、P12 验证。
2. 商城业务事务回滚时不得返回 success，已可靠接收后的重复通知不得重复履约。由 P08、P12 验证。
3. 同一商城的不同店铺与不同商城的同名用户不能串数据。尤其 S05 请求没有 mallId。由 P06、P09 验证。
4. 配置换址不得携带旧凭证。相同地址的密钥轮换也必须令旧向导过期。由 P07、P10、P11 验证。
5. 新密钥切换、旧地址在途通知、跨事件乱序同时出现时仍需正确验签和按单处理。由 P08、P12、P13 验证。

---

## 1. 里程碑和依赖

| 里程碑 | 任务与依赖 | 可演示结果 | 建议投入 |
| --- | --- | --- | --- |
| M1 协议对齐 | P01 | 平台验证通过的双向报文、失败用例和版本清单 | 2–3 人日 |
| M2 商城调用 | P02 → P03 → P04。P05 依赖 P02 | 独立 Java 工程能从试算走到订单补查及售后，支持其余玩法和工作台 | 7–10 人日 |
| M3 商城接收 | P06、P08 依赖 P02。P09 集成 P03–P06 和 P08 | 零手写接收 Controller，三类事件可靠应答，单构件兼容报告 | 7–10 人日 |
| M4 平台配置 | P07 依赖 P01。P10 依赖 P07。P11 依赖 P10 和 P09 的配置格式 | 一键预览，授权后原子保存，旧页面冲突可恢复 | 5–8 人日 |
| M5 首团和候选版 | P12 依赖 P09。P13 汇合 P11、P12 | 最小商城闭环、隔离环境证据、RC1 发布包和回滚演练 | 5–8 人日 |

**估算共 26–39 人日**，按一名熟悉平台的研发承担主要工作、已有可用的测试依赖和评审支持估计。未计审批等待、网络开通、构件仓库搭建和真实商城改造。估算用于排期，不能视为承诺工期。

**建议先证明最难的环节**　P01 完成后先做 P02、P03、P08，用一笔订单验证“写出后超时”和“可靠接收后丢失回执”。若出现重复支付或提前应答，先解决再扩到全部调用。P07–P10 的版本与事务设计可独立评审。先完成 P12 离线样例，再与 P11 联合验证，避免依赖开发者页面才能测试 SDK。

## 2. 文件地图

`平台/` 表示现有 `groupbuy-market-plus`，`SDK/` 表示同仓库 `groupbuy-sdk-java/`。下列缩写是本计划的路径前缀，括号中列出的文件名按同一目录展开。新文件位置均为提案。

| 前缀 | 根目录 | 职责 |
| --- | --- | --- |
| `K` | `SDK/groupbuy-sdk-core/src/main/java/groupbuy/sdk` | model、protocol、error、observe 公共类型 |
| `C` | `SDK/groupbuy-sdk-client/src/main/java/groupbuy/sdk/client` | GroupBuyClient、HTTP 传输与操作级策略 |
| `S` | `SDK/groupbuy-sdk-server/src/main/java/groupbuy/sdk/server` | provider、protocol、notify、security、GroupBuyReceiver |
| `B` | `SDK/groupbuy-spring-boot-starter/src/main/java/groupbuy/sdk/boot` | 配置绑定、自动装配、路由适配 |
| `E` | `SDK/groupbuy-sdk-example/src/main/java/groupbuy/sdk/example` | 示例商城、模拟端、可靠接收和演练 |
| `OA、OT、OC、OD、OI` | `平台/groupbuy-ops/groupbuy-ops-{api,trigger,case,domain,infrastructure}/src/main/java/groupbuy/ops` | 按顺序分别对应 API、入口、用例、领域、适配器 |
| `OR` | `平台/groupbuy-ops/groupbuy-ops-app/src/main/resources` | MyBatis XML |
| `OX` | `平台/groupbuy-ops/groupbuy-ops-app/src/test/java/groupbuy/ops` | 持久化与鉴权集成测试 |
| `CX` | `平台/groupbuy-core/groupbuy-core-app/src/test/java/groupbuy/market/plus/test/unit` | 公开协议和真实发送网关测试 |
| `W` | `平台/groupbuy-ops-web/src` | 服务配置、接口请求、门户文档 |

测试前缀 `K-test`、`C-test`、`S-test`、`B-test`、`E-test`、`OC-test`、`OI-test`、`OT-test` 表示相应路径的 `src/main/java` 换成 `src/test/java`。Java 的独立公开模型按同名 `.java` 建文件。测试资源统一放在相应模块的 `src/test/resources`。SDK 以 Maven 聚合工程构建，示例不随公共构件发布。

### 验证命令约定

从表中对应仓库根目录运行。把 `<模块>`、`<测试>` 替换为每项标注的确切值。若首次执行还没有目标类，编译因缺少该类失败可作为初始失败证据。依赖下载、环境错误或零测试执行均不能作为有效断言。

| 代号 | 命令与通过标准 |
| --- | --- |
| V1 | SDK 根目录运行 `mvn -pl <模块> -am test -Dtest=<测试> -Dsurefire.failIfNoSpecifiedTests=false`，核对目标报告至少执行 1 项且失败数为 0 |
| V2 | 平台根目录运行 `mvn -f groupbuy-core/pom.xml test -DskipTests=false -Dtest='<测试>' -Dsurefire.failIfNoSpecifiedTests=false`，核对 Core App 报告 |
| V3 | 平台根目录运行 `mvn -f groupbuy-ops/pom.xml test -DskipTests=false -Dtest='<测试>' -Dsurefire.failIfNoSpecifiedTests=false`，核对实际命中的 OPS 模块报告 |
| V4 | 在 `groupbuy-ops-web` 运行 `node --experimental-strip-types --test test/*.test.mjs` 和 `npm run build`。浏览器另验桌面、手机和键盘操作，验证后关闭浏览器 |
| V5 | SDK 根目录 `mvn clean verify`，再执行 P09 消费工程和 P12 隔离演练。检查示例没有进入正式依赖树、目标场景未跳过 |

V1 与 V5 均以 SDK 聚合工程运行。候选兼容工程通过本地 Maven 仓库消费同一批构件，不发布到远端。

每项的“通过后提交”都包含 `git diff --cached --check`、逐项核对范围、确认日志与产物不含真实凭证。下面的提交标题是建议，不代表提交已经创建。

## 3. 逐项实施

### P01　建立双向报文基线

**平台仓库**　新增 `contracts/groupbuy/v1/{manifest.json,client/,receiver/,notify/,paths.json}`。新增 `CX/contract/ExternalMallContractUnitTest.java`、`OI-test/infrastructure/gateway/MallServiceContractTest.java`。复用 `CX/mall/ShopSsoLaunchHttpUnitTest.java`、`CX/mall/MallAudienceTagQueryHttpUnitTest.java`、`CX/notify/MallWebhookGatewayUnitTest.java` 和 `CX/trade/CustomerProfileGatewayUnitTest.java`。测试资源从仓库契约目录复制至测试类路径，不放进生产 JAR。

- [x] 写失败断言。`fixtureInventory()` 校验 12 个能力、6 条接收路由和 3 个事件都具备成功和拒绝样本。`wireShape()` 校验 C01 成功为 201、C09 为 POST 查询、S05 无 data、S06 回应字节等于 success。
- [x] 用 V2 `ExternalMallContractUnitTest` 和 V3 `MallServiceContractTest` 复现缺失或不匹配的样本。
- [x] 从真实 Controller、请求 DTO、发送网关和独立验签样例产生或核实样本，保留 JSON 空白、偏移时间、数字精度、缺失字段和 null 差异。清单记录平台提交、样本版本、方向、方法、相对路径、文件摘要和预期动作。凭证使用占位符，验签测试运行时生成密钥。
- [x] 同命令复测，另以改动一个换行、交换店铺号和将 S05 包装成信封的反例证明断言有效。冻结标准路径向量，含带目录前缀、结尾斜杠和非法地址。
- [x] 通过后提交 `test: 固化商城双向接入协议和通知样本`。交给 SDK 的副本须可离线复用。

### P02　打通独立 Java 试算和错误处理

**SDK 工程**　新增根 `pom.xml`、本步骤涉及的 core/client 两个 POM、共享的 `../contracts/groupbuy/v1/` 测试资源、`K/protocol/{JsonCodec,RequestContext,EndpointSpec}.java`、`K/error/GroupBuyException.java`、`K/observe/SdkObserver.java`、`K/model/{TrialRequest,Trial}.java`、`C/{GroupBuyClient,DefaultGroupBuyClient}.java`、`C/http/{HttpTransport,ApacheHttpTransport,RetryPolicy}.java`。后续模块在对应任务加入聚合工程。

- [x] 写 `C-test/TrialClientTest.java` 和 `C-test/TransportPolicyTest.java`。断言试算价 89.00、空团列表、UTF-8 店铺编号、401/E0043、HTTP 200 下 E0058、未知字段兼容及响应超限。
- [x] V1 `groupbuy-sdk-client`，测试 `TrialClientTest,TransportPolicyTest`。先确认没有可用客户端。
- [x] 实现 C03 和第 4 节失败模型。`HttpTransport.execute(HttpRequest) → HttpResponse` 只尝试一次。禁用隐式重试、跳转和 Cookie。注入时钟与等待策略，连接池、请求取消和关闭行为可观测。复用一份上下文，不将身份放入静态变量。
- [x] 复测并发调用两个商城无身份交叉、503 后成功只发两次、E0058 只发一次、总预算耗尽不再等待。检查依赖树没有 Spring 和平台 JAR。
- [x] 通过后提交 `feat: 支持商城试算与可诊断的调用结果`。

### P03　开团、两种参团、付款确认和订单补查

**SDK 工程**　修改 `C/{GroupBuyClient,DefaultGroupBuyClient}.java`，新增 `C/trade/OrderOperations.java` 和 `K/model/{OpenRequest,JoinRequest,InviteJoinRequest,LockedOrder,PaymentRequest,PaymentResult,OrderQuery,OrderSnapshot}.java`。

- [x] 写 `C-test/OrderLifecycleTest.java`。断言 open 携带通知目标，join 只传 teamId，joinByInvite 只传 inviteId。支付确认字段集合恰为 merchantId、userId、outTradeNo、outTradeNoPayTime。
- [x] V1 `groupbuy-sdk-client`，测试 `OrderLifecycleTest`。先让模拟端接收锁单后断开，确认缺少恢复路径。
- [x] 实现 C04–C06。构建一次不可变的锁单意图和序列化正文。补查精确保留大小写。保留付款时间、退回标志、订单与组队两个状态。不允许从未知状态推断可以发起支付。
- [x] 复测 E0031、E0051、已关单后付款、两次付款确认及同单不同意图。手动开写重试时两次正文逐字节一致，关闭时失败只发一次。
- [x] 通过后提交 `feat: 支持拼团锁单付款及原单补查`。

### P04　售后、进度、邀请和免拼

**SDK 工程**　扩展 GroupBuyClient 及实现，新增 `C/trade/{AfterSaleOperations,TeamOperations}.java`，`K/model/` 新增 C07–C12 表中相应请求与结果类。

- [x] 写 `C-test/AfterSaleAndTeamTest.java`，断言 C07 repeat 不等于退款到账、C08 成功空 data 正常、C09 路径参数正确、C10 原始用户编号不变、C11 零余额有效、C12 重放不再扣机会。
- [x] V1 `groupbuy-sdk-client`，测试 `AfterSaleAndTeamTest`，确认缺少相应操作。
- [x] 实现 C07–C12。明确区分新退款成功和历史请求回报，隔离 FAILED 限制。仅 C08 在明确开启写重试后可重发相同结果。免拼和退单不自动重放。
- [x] 模拟退款结果写入后断连，补查返回已成功。未知状态透传。对 64/65 位单号、跨店冲突、退款单号缺失、重复邀请与不可免拼场景复测。
- [x] 通过后提交 `feat: 补齐退单退款和组队经营能力`。

### P05　商城和店铺工作台跳转、标签查询

**SDK 工程**　扩展 GroupBuyClient 及实现，新增 `C/workspace/WorkspaceOperations.java`、`K/model/{LaunchRequest,Launch,TagQuery,TagPage}.java`。

- [x] 写 `C-test/WorkspaceClientTest.java`。断言两类跳转互斥，成功响应 HTTP 201、60 秒，标签 limit=100 可用、101 拒绝，游标保留原值，末页为 null。
- [x] V1 `groupbuy-sdk-client`，测试 `WorkspaceClientTest`，确认特殊响应状态未被正确处理。
- [x] 实现 C01、C02，区分授权失效、员工无权和平台不可用。客户端不保存单点登录凭证、不自动打开浏览器。禁止在 toString、异常和访问日志输出完整跳转地址。
- [x] 复测一次性链接超时不重发、运营请求误带店铺号被拒绝。对照 P01 清单核实全部 12 项能力。
- [x] 通过后提交 `feat: 支持商城工作台授权跳转和人群标签查询`。

### P06　接收商城查询并提供五条标准路由

**SDK 工程**　新增 server POM、`S/GroupBuyReceiver.java`、`S/protocol/{InboundRequest,OutboundResponse,RouteRegistry}.java`、`S/security/BearerVerifier.java`、`S/provider/{AuthorizationProvider,ShopDirectoryProvider,SkuProvider,CustomerEligibilityProvider}.java`。在 `K/model/` 建设计第 5.2 节同名查询与结果类型。

- [x] 写 `S-test/ProviderContractTest.java` 和 `S-test/MallIsolationTest.java`。覆盖授权决策、店铺目录、SKU 搜索和复核、用户标签的缺失和空值。断言 S01–S04 成功有 data，S05 成功正文无 data。
- [x] V1 `groupbuy-sdk-server`，测试 `ProviderContractTest,MallIsolationTest`。确认 S05 套信封和商城运营误带单店权限两种错误均能被发现。
- [x] 实现 `handle(InboundRequest)` 和四类查询服务。先鉴权，再校验本地绑定与字段，最后调用业务实现。区分协议错误、明确授权拒绝、业务依赖不可用。按各网关的字节上限约束响应。
- [x] 复测不同商城同一 userId、错误路径凭证、跨商城正文、空店铺集合、重复 SKU、第 101 个 SKU、无效价格与标签。以相同样本分别验证平台解析器和 SDK 输出，核对成功、拒绝和缺失语义。
- [x] 通过后提交 `feat: 提供商城授权商品和资格查询接收服务`。

### P07　为标准配置建立并发保护

**平台仓库**　新增 `groupbuy-ops/db/migration/2026-12-26-1-sdk-service-config-revision.sql`，同步 `db/init.sql`。修改 `OD/domain/mall/developer/adapter/repository/IDeveloperMallRepository.java`、`OI/infrastructure/adapter/repository/DeveloperMallRepository.java`、`OI/infrastructure/dao/IDeveloperMallDao.java`、`OR/mybatis/mapper/developer_mall_mapper.xml`。在 `OC/cases/mall/integration/` 修改 `ShopAuthorizationConfigurationCase`、`MallShopDirectoryConfigurationCase`、`MallSkuConfigurationCase`、`MallCustomerProfileConfigurationCase` 和 `MallBearerPolicyCase` 的外部写入口。

- [x] 新增 `OX/infrastructure/adapter/repository/MallServiceRevisionPersistenceTest.java`。断言初始值 0，五类单项保存、只改凭证、首次建配置均推进版本。失败回滚不推进，A 商城写入不影响 B。
- [x] V3 `MallServiceRevisionPersistenceTest,MallBearerPolicyPersistenceTest,MallSkuConfigurationPersistenceTest`。缺列或同址轮换未推进时应失败。
- [x] 新增 `service_config_revision BIGINT NOT NULL DEFAULT 0`。在已有商城行锁中实现 `serviceConfigRevision(mallId)` 和 `advanceServiceConfigRevision(mallId,expected)`。条件更新失败转 E2005。只有外部公开保存入口推进一次，内部共享的包内保存方法不推进。签发预留冲突、撤权和不存在的商城沿用现有规则。
- [x] 同步各 H2 测试中独立定义的开发者商城表。用隔离 MySQL 8 分别验证既有库增量和空库初始化，校验旧数据初值、两个会话竞争、影响行数、失败回滚。检查旧版读写不依赖列顺序。H2 结果单独记录。
- [x] 通过后提交 `feat: 为商城服务配置增加并发版本保护`。先全量部署版本写入，再开启新向导。回退应用保留列，禁止自动删列。

### P08　通知验签与可靠接收

**SDK 工程**　扩展 `S/GroupBuyReceiver.java`，新增 `S/security/{WebhookVerifier,WebhookKeyProvider}.java`、`S/notify/{TradeNotificationHandler,NotificationDispatcher,Receipt}.java`、`K/model/{TeamCompleted,TeamTimeout,OrderCloseRequired}.java`。使用 P01 原始字节样本和独立签名器。

- [x] 写 `S-test/WebhookVerifierTest.java` 和 `S-test/NotificationDispatcherTest.java`。断言时间偏差 ±300 秒接受、±301 秒拒绝。同一 JSON 改空白后拒绝。错头、重头、错商城和空处理结果均无成功回执。
- [x] V1 `groupbuy-sdk-server`，测试 `WebhookVerifierTest,NotificationDispatcherTest`。先证明签名前反序列化再拼装会破坏原始字节校验。
- [x] 实现第 6 节的签名、归属、事件路由和 Receipt 映射。仅 ACCEPTED、DUPLICATE 返回纯文本 success。RETRY、CONFLICT 和未知事件分别按 503、409、422 处理。向处理器提供原始正文摘要以核对重复事件。禁止进程内防重缓存抢先确认。
- [x] 以平台网关生成的签名和[第一批独立验签文件](../../../groupbuy-ops-web/src/views/portal/verify-notification.mjs)交叉验证。旧钥、新旧并存、仅新钥三段切换，同一事件重试仍按 eventId 去重。验签失败不得调用商家处理器。
- [x] 通过后提交 `feat: 支持回调轮换验签与可靠接收应答`。

### P09　自动装配、配置检查与宿主兼容

**SDK 工程**　新增 Starter POM、`B/{GroupBuyAutoConfiguration,GroupBuyProperties,ReceiverMvcConfiguration,ReceiverController,StartupChecks}.java`、`groupbuy-spring-boot-starter/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。新增 `compatibility/{java-client,boot27,boot34}/pom.xml` 与各自 `src/test/java/groupbuy/compat/ConsumerTest.java`。这些消费工程独立于 SDK 编译单元。

- [x] 写 `B-test/StarterContextTest.java` 和 `B-test/ReceiverMvcTest.java`。断言默认不暴露路由、纯客户端无需 MVC、商品服务只注册两个路由、开启服务缺少 Bean 或凭证时启动失败并指明配置项。
- [x] V1 `groupbuy-spring-boot-starter`，测试 `StarterContextTest,ReceiverMvcTest`，先确认没有自动发现或路由注册时的失败。
- [x] 实现本地前缀和公网地址分离、可替换时钟与密钥提供器、按能力条件装配、冲突检查和日志脱敏。禁用功能不实例化其依赖。不能依赖宿主扫描 SDK 包。读取原始请求时校验已知长度和实际读取上限。保留商城安全链，不覆盖宿主响应处理。
- [x] `mvn clean install` 后用指定 JVM 分别运行 `mvn -f compatibility/java-client/pom.xml test`、`mvn -f compatibility/boot27/pom.xml test -Dboot.version=2.7.18`、同命令切换 2.7.12 和 `mvn -f compatibility/boot34/pom.xml test`。按设计第 2.3 节记录 JVM、Boot、实际依赖树、启动、调用、验签结果。JDK 8 必须运行实际字节码，不能只验 target。
- [x] 通过后提交 `feat: 支持商城按需装配客户端和接收入口`。若单 Starter 的同一制品不能同时运行，先提交兼容性评估，限制对外承诺范围，再决定是否拆适配层。

### P10　开发者中心预览和整批保存

**平台仓库**　新增 `OA/api/mall/integration/MallSdkConfigurationApi.java`、`OT/trigger/http/MallSdkConfigurationController.java`、`OC/cases/mall/integration/MallSdkConfigurationCase.java`、`OD/domain/mall/integration/model/valobj/StandardEndpointPlan.java`。在 `OI/infrastructure/adapter/repository/` 复用并抽出 ShopAuthorizationConfigurationStore、MallShopDirectoryConfigurationStore、MallSkuConfigurationStore、MallCustomerProfileConfigurationStore 的纯地址校验能力，通过对应领域仓储暴露只读检查。原单项保存仍使用同一判断。

- [x] 新增 `OC-test/cases/mall/integration/MallSdkConfigurationCaseTest.java`、`OT-test/trigger/http/MallSdkConfigurationControllerTest.java`、`OX/infrastructure/adapter/repository/MallSdkConfigurationPersistenceTest.java`。断言 GET 不返回凭证，预览无写入，S04 不准入时零写入，第五项写失败后前四项和版本一起回滚。
- [x] V3 `MallSdkConfigurationCaseTest,MallSdkConfigurationControllerTest,MallSdkConfigurationPersistenceTest`。确认旧版本、换址无凭证、全局认证下的未选项缺凭证，均能复现失败。
- [x] 按第 7.2 节实现 `snapshot(actor,mallId)`、`preview(actor,mallId,draft)`、`apply(actor,mallId,request)`。actor 取自会话。输入与输出显式映射，不将请求 DTO 传入领域，不序列化凭证明文到异常或日志。
- [x] 聚合保存只调用一次 withLockedMall，锁内复核 CONFIGURATION、revision 与实际准入。复用已有包内 save 方法和 SKU 成对写逻辑，最后开全局认证，再递增一次版本。不得逐个调用外部 HTTP 保存接口。
- [x] 复测版本 7 → 8 的竞争、提交前撤权、切换商城、旧 SKU 共享凭证、S05 省略、S06 不落表、预览后允许列表改变等场景。DTO 被序列化到日志时凭证不得出现。
- [x] 通过后提交 `feat: 支持商城标准接入地址预览和原子保存`。

### P11　标准配置向导与公开接入说明

**平台仓库**　修改 `W/api/mall-services.ts`、`W/views/developer/DeveloperMallView.vue`、`W/components/developer-malls/MallServicesPanels.vue`。新增同目录 `MallStandardSetup.vue`、`standard-endpoints.ts`。更新 `W/views/portal/PortalDocs.vue`、`PortalFaq.vue`、`groupbuy-ops-web/README.md` 与 `groupbuy-ops/README.md`。保留单项面板。

- [x] 新增 `groupbuy-ops-web/test/standard-endpoints.test.mjs`，复用 P01 的 paths.json。断言带 /groupbuy/ 前缀不丢路径、不重复斜杠，禁危险路径、越长地址和不匹配端点。模板只有变量名，不能含令牌。
- [x] 运行 V4 确认缺少生成与状态处理逻辑时失败。为既有请求封装补充 POST 能力，保持原 PUT 调用类型与行为。
- [x] 实现“填写 → 预览差异 → 确认保存 → 重读状态”。预览不发凭证。使用服务端结果决定能否保存。修改草案后失效旧预览，切换商城中止旧读请求。提交超时先重读，HTTP 409/E2005 保留非敏感草案并清空凭证。
- [x] V4 通过后实跑 360 和 1360 像素视口、长 URL、全部权限与无权限、键盘焦点、后退刷新和慢响应。核对单独 WEBHOOK_KEY 权限看不到配置向导，内部商城界面无外部向导。分别记录模拟接口和真实 OPS 结果。
- [x] 通过后提交 `feat: 引导外部商城使用标准路径接入 SDK`。门户按验证过的版本展示依赖与示例，未获发布授权前不挂不可用下载地址。

### P12　最小商城闭环和异常演练

**SDK 工程**　新增示例 POM、`E/{ExampleApplication,ExampleProviders,ExampleOrderService,ReceiptService,ActionWorker}.java`、`E/offline/PlatformStub.java`、`groupbuy-sdk-example/src/main/resources/{schema.sql,application-offline.yml,application-integration.yml}`、`groupbuy-sdk-example/README.md` 和 `scripts/run-scenarios.sh`。H2 与 JDBC 只允许出现在示例及测试作用域。

- [x] 写 `E-test/FirstTeamTest.java`、`E-test/ReceiptRecoveryTest.java`、`E-test/RefundAndVirtualTeamTest.java`。准备两家商城、相同单号和多家店铺。第一次接收事务主动回滚，第二次提交后模拟丢失应答，第三次发送同一事件。
- [x] V1 `groupbuy-sdk-example`，测试 `FirstTeamTest,ReceiptRecoveryTest,RefundAndVirtualTeamTest`。先用中途崩溃证明缺少可靠记录时恢复断言失败。
- [x] 实现示例订单状态、接收记录和动作表。业务处理器在独立 Spring 事务中同步保存，事务提交后再返回 Receipt。按原订单状态执行履约、关单和退款，模拟渠道以稳定业务号幂等。工作线程支持进程重启、逐笔补跑、人工核对。
- [x] 用 `bash scripts/run-scenarios.sh offline` 跑普通团和混合超时；其他异常路径由 SDK、示例专项测试覆盖。断言两人团恰好两笔履约，混合超时订单各自产生一次正确动作，退款晚到和重复回调不重复执行。重开文件数据库并重建处理器后仍能处理未完成任务。不得操作已有运行环境。
- [ ] 在隔离环境完成 P11 配置，按示例 README 准备可售商品、两名用户、回调服务和测试密钥。使用 `bash scripts/run-scenarios.sh integration`，记录真实平台试算、首团、通知、补查、退款和密钥轮换。外部依赖缺失时标为未验证，不得用 offline 结果替代。
- [x] 通过后提交 `feat: 提供可复现首团和异常交易的商城接入示例`。交付初始化数据、启动方式、预期结果及按运行编号清理说明。

### P13　跨工程验收与候选发布

**两个工程交付物**　SDK 的 `README.md`、`CHANGELOG.md`、`docs/compatibility.md`、`docs/integration-checklist.md`、`scripts/verify-contracts.sh`。平台的 `README.md`、`groupbuy-core/README.md`、`groupbuy-ops/README.md` 和门户文档。产物包括四个公共构件及源码、依赖清单、校验摘要、样例源码和版本映射。不上传示例服务与测试数据。

- [x] 编写发布检查。刻意删除一条协议样本、引入示例依赖或省略一个目标测试报告，`bash scripts/verify-contracts.sh` 必须返回非零并指出缺失项。恢复后对两个工程锁定的样本和清单做一致性检查。
- [x] 运行 V5、V2 `*UnitTest`、`mvn -f groupbuy-ops/pom.xml clean package -DskipTests=false`、V4。独立记录执行、失败、跳过数量和原因。依赖 Redis 的测试使用专用实例，记录是否实际执行。
- [ ] 使用同一个候选构件完成 A01–A10。按 P07 演练数据迁移及兼容回退。旧回调地址仍能处理旧团，确认更改新团目标未修改历史绑定。开发者中心只显示本地准入检查，不宣称已通过连通性测试。
- [x] 将验收记录关联到 SDK 提交、平台提交、协议清单、数据库版本、运行组合和测试运行编号。对无关的既有跳过说明影响。任何未通过或未实测的关键交易路径不得标记可正式交付。
- [x] 按业务提交 `docs: 交付 Java SDK 候选版接入与回滚说明` 和 `docs: 更新开放平台 SDK 接入指南`。先在本地或已授权的内部构件仓库验证可解析，执行对外发布前确认仓库、命名权、版本和发布授权。

## 4. 覆盖追踪与交接

| 设计范围 | 任务 | 评审材料 |
| --- | --- | --- |
| 第 1–2 节，边界和依赖 | P01、P02、P09、P13 | 模块依赖树、宿主兼容矩阵、构件清单 |
| 第 3–4 节，C01–C12、结果与重试 | P02–P05、P12 | 请求录制、异常分类、实际发送次数、支付与补查对账 |
| 第 5 节，S01–S05 与装配 | P06、P09 | 真实网关解析、启动检查、路由和租户隔离报告 |
| 第 6 节，S06 通知 | P08、P12 | 签名向量、接收事务、事件冲突和幂等动作记录 |
| 第 7 节，标准配置 | P07、P10、P11 | 两会话竞争、回滚证明、权限矩阵、桌面及手机截图 |
| 第 8–10 节，验证与发布 | P01、P12、P13 | 业务结果、构件摘要、灰度回滚记录、版本清单 |

### 验收记录模板

| 场景 | 核对结果 | 环境和证据 | 当前状态 |
| --- | --- | --- | --- |
| A01、A09 | 普通团四类实现、选择性暴露、三种宿主接入组合 | 依赖树、路由清单、空白消费工程 | 已做本地验证，真实商城待验 |
| A02、A03 | 原单恢复、可靠接收、重复消息无重复动作 | 请求录制、事件记录、订单与动作表 | 已做本地验证，真实商城待验 |
| A04、A05 | 超时、迟到支付、虚拟成团、退款先到 | 各单状态、渠道模拟账本、退款回报 | 已做本地验证，真实商城待验 |
| A06、A08 | 安全拒绝与用户资格、邀请、免拼行为 | 原文验签向量、拒绝码、授权及标签结果 | 已做本地验证，真实商城待验 |
| A07、A10 | 版本竞争、权限变更、旧团仍可接收 | MySQL 事务证据、双地址接收记录、回退步骤 | 已做本地验证，真实商城待验 |

**实施起点**　P01 先在平台侧固化双向协议样本，不依赖 独立远端仓库和候选包发布位置。进入 SDK 开发前核对目标商城实际 JDK、Spring Boot 版本和仓库位置。兼容性验收按 D01 执行。
