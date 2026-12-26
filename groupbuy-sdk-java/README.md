# 团一团 Java SDK

版本 `1.0.0-RC2`，面向开放平台 HTTPS 商城。代码暂与拼团平台同仓，SDK 使用自己的 Maven 聚合工程，不引入平台内部模块。平台根 POM 的构建范围保持不变。

## 一次运行最小商城

在仓库根目录执行，构建使用 JDK 17、Maven 3.9。首次运行需要 Maven 依赖源。验证脚本另外使用 Python 3 和 Bash。

```bash
cd groupbuy-sdk-java
mvn clean install
bash scripts/verify-contracts.sh
bash scripts/run-scenarios.sh offline
```

离线指演练时不访问外部平台，不代表 Maven 初次构建无需网络。预期出现 `fulfilled=2, refunded=1, closed=1, events=2`。演练过程和隔离联调准备见[示例商城](groupbuy-sdk-example/README.md)。运行兼容性矩阵见[兼容性说明](docs/compatibility.md)。

## 选择接入方式

| 消费模块 | 用途 |
| --- | --- |
| `groupbuy-sdk-client` | 纯 Java 调用，对接 12 项平台能力。 |
| `groupbuy-sdk-server` | 自有框架传入原始请求，调用 GroupBuyReceiver.handle 并原样输出状态码、内容类型和字节。 |
| `groupbuy-spring-boot-starter` | 同时取得 client 和 server，自动装配 Spring MVC 接收入口，可按进程仅启用需要的服务。 |
| `groupbuy-sdk-core` | 共享协议模型、校验、异常和观察接口，由前三者传递引入。 |

示例应用不被任何正式模块依赖。构件已在本地构建，对外仓库尚未发布。消费侧先按前文安装本地构件，并检查宿主依赖管理，特别是 Spring Boot 2.7 对 HttpClient 5 的传递版本覆盖。

```xml
<dependency>
    <groupId>top.xiaoming-programming</groupId>
    <artifactId>groupbuy-spring-boot-starter</artifactId>
    <version>1.0.0-RC2</version>
</dependency>
```

## 商城调用平台

在应用中复用一个与商城绑定的客户端，应用退出时关闭。Starter 已管理客户端生命周期时直接注入 GroupBuyClient。已有统一重试层时，把 SDK 尝试次数设为 1。只允许由商城后端配置地址和凭证。

```java
try (GroupBuyClient api = GroupBuyClient.builder()
        .mallId("1000000001")
        .platformBaseUrl(System.getenv("GROUPBUY_PLATFORM_URL"))
        .apiKey(System.getenv("GROUPBUY_API_KEY"))
        .callbackUrl("https://api.example.com/groupbuy/trade/notify")
        .build()) {
    Trial trial = api.trial(new TrialRequest("qinghe-01", "user-1001", "TEA-001"));
    LockedOrder locked = api.open(OpenRequest.builder()
            .merchantId("qinghe-01").userId("user-1001").goodsId("TEA-001")
            .activityId(trial.getActivityId()).outTradeNo("mall-order-001").build());
    // 将拼团订单号、团号、商品价和支付截止时间保存到原商城订单。
}
```

示例为普通单档团。多档需传选中的 tierId。先存本地订单意图与原单号，再锁单。只有仍可付款的订单才能发起支付。商城以锁定的商品价计算整单应付，核实渠道到账后，以原付款时间调用 confirmPayment。不能将已付款等同于成团。

| 场景 | 方法 | 默认重试 |
| --- | --- | --- |
| 商城运营、店铺工作台 | launch，分别传 LaunchRequest.operations 或 LaunchRequest.shop | 不重发一次性凭证 |
| 标签、试算、订单、组队、免拼余额 | listTags、trial、getOrder、getTeam、getSkipBalance | 可恢复故障至多再试一次 |
| 锁单 | open、join、joinByInvite | 默认一次，显式设 writeAttempts(2) 可按同一意图重发 |
| 付款和整单退款回报 | confirmPayment、reportRefund | 默认一次，显式开启后复用原始时间和原单号 |
| 退单、生成邀请码、使用免拼 | refund、createInvite、useSkip | 不自动重发 |

参数不合法会在本地拒绝。远端拒绝或传输失败抛出 GroupBuyException，检查 code、outcome、nextAction 和 requestId。写入结果 UNKNOWN 时，优先补查，禁止换单号重复收款。SDK 只处理单次请求预算内的重试。原始订单状态码和组队状态码分别保留，不认识的状态必须先核实，不能直接发货。

## 平台调用商城

在开发者中心「我的商城 → 管理接入 → SDK 标准配置」填写公网 HTTPS 基础地址。预览不会请求商城，也不发送服务凭证明文。按页面差异确认保存，复制生成的模板，将变量注入到商城服务端。已有网关重写路径时，按网关转发后的路径调整 path-prefix，保留外部 public-base-url。

| 服务键 | 相对地址 | 必须提供的业务 Bean |
| --- | --- | --- |
| shop-auth | POST /shop/authorize | AuthorizationProvider，单店和商城运营授权分别实现 |
| shop-profile | POST /shop/profile | ShopDirectoryProvider |
| sku-search、sku-verify | POST /sku/search、POST /sku/verify | SkuProvider |
| customer-eligibility | GET /customer/eligibility | CustomerEligibilityProvider，按需启用，响应不包 data |
| trade-notify | POST /trade/notify | TradeNotificationHandler，三个事件方法都应实现 |

商城查询入口按全局或逐项 Bearer 开关校验，凭证来自商城。关闭 Bearer 时，商城必须用网关和网络边界保护查询入口。S05 用户资格请求只携带 userId，不能将请求中的任意商城标识作为切换租户的依据。服务应按进程绑定商城。

```yaml
groupbuy:
  enabled: true
  mall-id: "1000000001"
  client:
    platform-base-url: "${GROUPBUY_PLATFORM_URL}"
    api-key: "${GROUPBUY_API_KEY}"
    budget-millis: 8000
    read-attempts: 2
    write-attempts: 1
  receiver:
    enabled: true
    path-prefix: "/groupbuy"
    public-base-url: "https://api.example.com/groupbuy"
    enabled-endpoints: [shop-auth, shop-profile, sku-search, sku-verify, trade-notify]
    global-bearer: true
    credentials:
      shop-auth: "${MALL_SHOP_AUTH_TOKEN}"
      shop-profile: "${MALL_SHOP_PROFILE_TOKEN}"
      sku-search: "${MALL_SKU_SEARCH_TOKEN}"
      sku-verify: "${MALL_SKU_VERIFY_TOKEN}"
    webhook:
      verification-keys: ["${GROUPBUY_WEBHOOK_KEY}"]
      max-clock-skew-seconds: 300
```

根开关默认关闭。启用后 client 默认开启，receiver 仍需显式开启。只做商品服务时关闭 client，接收端仅列出两个 SKU 键。自定义映射可为 receiver.paths 下的每个服务键填写以斜杠开头的相对路径。回调依次取开团请求的受控覆盖值、client.callback-url、public-base-url 加 /trade/notify。使用自定义通知路径时，显式指定对外回调地址。请按需配置宿主安全链，避免统一响应处理器包装资格和通知响应。

## 交易接收与轮换

先验签再处理事件。实现 [交易接收接口](groupbuy-sdk-server/src/main/java/groupbuy/sdk/server/notify/TradeNotificationHandler.java)，在本地事务中保存唯一事件和逐单任务，提交后返回 ACCEPTED。同一 eventId 和原文摘要已可靠保存才返回 DUPLICATE。正文冲突返回 CONFLICT，暂时失败返回 RETRY。禁止用内存防重后立即确认。示例见 [ReceiptService](groupbuy-sdk-example/src/main/java/groupbuy/sdk/example/ReceiptService.java)。

- 成团只按清单履约且跳过退款中、已退款和已关闭订单。虚拟名额不会产生发货任务。
- 超时和余单事件按商城实际支付状态关单或退款。迟到付款返回 refundRequired 时核对原付款，资金操作由商城负责。
- 在接收端同时部署新旧两把 Base64 密钥后，再在开发者中心手动启用新版本。确认旧请求处理完毕再移除原密钥。切换回调地址时保留旧团入口。
- 验签取原始请求体字节和 Unix 秒。门户已有独立的 [Node.js 验签样例](../groupbuy-ops-web/src/views/portal/verify-notification.mjs)。不得在客户端、日志和异常中复制安全凭证。

更多信息见[技术设计](../docs/superpowers/specs/2026-12-26-groupbuy-java-sdk-design.md)、[联调清单](docs/integration-checklist.md)和[变更记录](CHANGELOG.md)。

## 本地候选包

完成消费矩阵和协议校验后，在本目录执行 `bash scripts/package-rc.sh`。制品位于 `target/release/`，包含独立的最小商城 JAR、四个公共构件及源码 JAR、父 POM、测试源码、原始契约和 SHA256SUMS。该脚本只做本地封装，不发布到远程仓库。

## 专用联调通知入口（RC2）

仅在测试接收环境将 `trade-test` 加入 `groupbuy.receiver.enabled-endpoints`，提供独立的 `SimulationHandler` Bean，并使用本商城的回调验签密钥。默认未开启。推荐使用独立测试主机，标准接收路径为 `/groupbuy/trade/test-notify`。处理器只写隔离测试记录，不得调用正式业务处理器。返回 true 后 SDK 应答纯文本 `test-success`。该应答只说明模拟消息已被测试处理器接收。

模拟请求带 `X-GroupBuy-Test: v1`，签名输入按 UTF-8 编码的 `GROUPBUY_TEST_V1`、换行、Unix 秒、换行、原始正文依次拼接。签名头与正式回调同名，签名域不同。模拟体 type 固定 TEST_ONLY，事件号和所有合成订单号以 TEST_ 开头，不携带真实订单。正式路由拒绝测试头和测试签名，测试路由绝不转发至 TradeNotificationHandler。仅启用正式回调的商城保持原有行为。

## RC2 试算关联

从 `Trial.getTrialRequestId()` 读取平台返回的可选编号，商城保存后传给 `OpenRequest.builder().trialRequestId(...)`、`JoinRequest.builder().trialRequestId(...)` 或 `InviteJoinRequest.builder().trialRequestId(...)`。不要用用户 ID、订单号或客户端生成的随机编号代替平台试算编号。未传时不影响原交易，追踪页面无法把未关联的试算自动归入后续订单。正式开团禁止使用专用测试通知路径。

独立接收进程的启动方式见 [test-notify 模式](groupbuy-sdk-example/README.md#rc2-专用测试回调进程)，完整配置见[平台开发者工具说明](../docs/developer-tools.md)。
