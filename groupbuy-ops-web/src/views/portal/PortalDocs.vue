<script setup lang="ts">
import { ArrowUpRight } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { serviceExamples, tradeEndpoints } from './trade-examples'
import verificationCode from './verify-notification.mjs?raw'
import verificationUrl from './verify-notification.mjs?url'

const route = useRoute()
const sections = [
  { id: 'quickstart', title: '快速接入' },
  { id: 'java-sdk', title: 'Java SDK 接入' },
  { id: 'credentials', title: '接入凭证与轮换' },
  { id: 'services', title: '授权与商品' },
  { id: 'customer-eligibility', title: '用户资格与人群标签' },
  { id: 'first-team', title: '完成第一笔拼团' },
  { id: 'trade', title: '拼团交易' },
  { id: 'webhooks', title: '结果回调与验签' },
  { id: 'developer-tools', title: '联调与排查' },
  { id: 'errors', title: '订单状态与异常处理' },
]

function responseExample(data: unknown) {
  return JSON.stringify({ code: '0000', info: '成功', data }, null, 2)
}

const profileExample = JSON.stringify({
  accountCreatedAt: '2026-11-30T18:00:00+08:00',
  completedOrderCount: 3,
  audienceTagIds: ['gold-member', 'new-member'],
}, null, 2)

const audienceTagsExample = JSON.stringify({
  code: '0000',
  info: '成功',
  data: {
    items: [{ tagId: 'gold-member', tagName: '金卡会员', enabled: true, availableToShops: true }],
    nextCursor: null,
  },
}, null, 2)

const launchExample = JSON.stringify({
  operatorId: 'staff-01', mallSessionId: 'session-001', externalShopId: 'qinghe-01',
}, null, 2)

const joinExample = JSON.stringify({
  merchantId: 'qinghe-01', userId: 'user-1002', goodsId: 'TEA-001', activityId: 100123,
  outTradeNo: 'mall-order-002', teamId: 'TEAM123',
}, null, 2)

const callbackFields = { mallId: '1000000001', merchantId: 'qinghe-01', activityId: 100123 }
const callbackExamples = [
  { ...callbackFields, eventId: 'MALL_TEAM:TEAM123', type: 'TEAM_COMPLETED', teamId: 'TEAM123', outTradeNos: ['mall-order-001', 'mall-order-002'] },
  { ...callbackFields, eventId: 'MALL_TEAM:TEAM456', type: 'TEAM_TIMEOUT', teamId: 'TEAM456', outTradeNos: ['mall-order-003'] },
  { ...callbackFields, eventId: 'MALL_CLOSE:ORDER789', type: 'ORDER_CLOSE_REQUIRED', teamId: 'TEAM789', orderId: 'ORDER789', outTradeNo: 'mall-order-004' },
]
</script>

<template>
  <div class="portal-docs">
    <aside class="docs-aside">
      <nav aria-label="文档目录">
        <h2>文档目录</h2>
        <RouterLink
          v-for="section in sections"
          :key="section.id"
          :to="{ path: route.path, hash: '#' + section.id }"
          :aria-current="(route.hash || '#quickstart') === '#' + section.id ? 'location' : undefined"
        >
          {{ section.title }}
        </RouterLink>
      </nav>
    </aside>

    <div class="docs-content">
      <header class="docs-intro">
        <h1>API 文档</h1>
        <p>从商城入驻到整团结果通知。按接入顺序查阅接口和请求示例。</p>
      </header>

      <section id="quickstart" aria-labelledby="docs-quickstart">
        <h2 id="docs-quickstart">快速接入</h2>
        <ol class="docs-steps">
          <li>
            <strong>申请接入</strong>
            <span>注册开发者账号，在「我的申请」提交商城主体、站点和联系人资料。</span>
          </li>
          <li>
            <strong>签发接口密钥</strong>
            <span>审核通过后，在「我的商城」查看 <code>mallId</code>，由接入负责人或获授权成员签发密钥。</span>
          </li>
          <li>
            <strong>部署回调验签</strong>
            <span>生成独立的回调签名密钥，在商城服务端配置验签并手动启用。首次开团前确认已有生效版本。</span>
          </li>
          <li>
            <strong>接通店铺与商品</strong>
            <span>配置授权核验、店铺资料、SKU 搜索和复核地址。商城使用老带新或人群限制时，再接入用户资格查询。</span>
          </li>
          <li>
            <strong>验证第一笔交易</strong>
            <span>店员从商城后台进入店铺工作区，发布普通两人团。用两个用户完成开团、参团与支付，核对整团通知和商城订单。</span>
          </li>
        </ol>
        <RouterLink class="docs-register" to="/register">快速注册 <ArrowUpRight :size="16" aria-hidden="true" /></RouterLink>
      </section>

      <section id="java-sdk" aria-labelledby="docs-java-sdk">
        <h2 id="docs-java-sdk">Java SDK 接入</h2>
        <p>候选版 1.0.0-RC2 与拼团项目同仓维护。先在 <code>groupbuy-sdk-java</code> 目录执行 <code>mvn clean install</code> 安装本地构件。尚未对外发布。</p>
        <pre><code>&lt;dependency&gt;
  &lt;groupId&gt;top.xiaoming-programming&lt;/groupId&gt;
  &lt;artifactId&gt;groupbuy-spring-boot-starter&lt;/artifactId&gt;
  &lt;version&gt;1.0.0-RC2&lt;/version&gt;
&lt;/dependency&gt;</code></pre>
        <ol class="docs-steps">
          <li><strong>配置地址</strong><span>在「我的商城 → 管理接入 → SDK 标准配置」填写商城基础地址，预览并保存。模板中填写环境变量名，真实密钥只保存在商城服务端。</span></li>
          <li><strong>提供业务服务</strong><span>接入 AuthorizationProvider、ShopDirectoryProvider、SkuProvider 和 TradeNotificationHandler。老带新或人群限制再启用 CustomerEligibilityProvider。</span></li>
          <li><strong>验证首团</strong><span>使用 GroupBuyClient 试算、开团并确认付款。商城可靠保存通知后返回 ACCEPTED，已保存的相同事件返回 DUPLICATE。禁止提前确认或重复发货。</span></li>
        </ol>
        <p>商城服务地址预览只检查本地配置规则。确认订单、退款和通知接收前，请在隔离环境完成实际联调。现有 HTTP 接口与自定义配置可继续使用。</p>
      </section>

      <section id="credentials" aria-labelledby="docs-credentials">
        <h2 id="docs-credentials">接入凭证与轮换</h2>
        <dl class="docs-pairs">
          <div><dt>接口密钥 · 商城调用团一团</dt><dd>在「我的商城 → 管理接入」签发。重新签发立即使旧密钥失效。仅在服务端发送下面的请求头。</dd></div>
          <div><dt>服务凭证 · 团一团查询商城</dt><dd>由商城提供。开启全局或接口 Bearer 认证时，为每个已配置的接口填写相应令牌，不含 Bearer 前缀。</dd></div>
          <div><dt>回调签名密钥 · 商城验证交易通知</dt><dd>由负责人或单独获得「管理回调密钥」权限的成员操作。持有「管理接口密钥」权限不会自动获得这项权限。</dd></div>
        </dl>
        <pre aria-label="开放接口请求头"><code>Authorization: Bearer &lt;商城接入凭证&gt;
Content-Type: application/json</code></pre>
        <p>普通接口使用 JSON 响应。<code>code</code> 为 <code>0000</code> 表示成功，<code>info</code> 为说明，<code>data</code> 为业务数据。</p>
        <h3>首次启用或轮换回调密钥</h3>
        <ol class="docs-steps">
          <li><strong>生成并保存</strong><span>在「回调签名密钥」生成新版本，明文只显示一次。若未保存，重新生成会替换待启用版本，当前签名不变。</span></li>
          <li><strong>先部署再启用</strong><span>将新密钥部署到商城所有回调接收实例。轮换期间同时支持新旧密钥验签，确认版本一致后，勾选部署确认并启用。</span></li>
          <li><strong>核对投递</strong><span>新通知和重试按发送时的生效版本签名。待切换前已发出的通知处理完毕后，移除旧验签密钥。操作超时先刷新核对，切勿盲目重新生成。</span></li>
        </ol>
        <p>凭证只保存在服务端安全配置中。请勿写入前端代码、日志或工单。若页面提示回调主密钥未配置，请联系平台运维。</p>
      </section>

      <section id="services" aria-labelledby="docs-services">
        <h2 id="docs-services">授权与商品</h2>
        <p>请先与平台核对商城服务 HTTPS 地址允许列表，再在「我的商城」维护授权核验、店铺资料、SKU 搜索和 SKU 复核地址。开启商城全局开关或接口的 Bearer 开关后，团一团调用时会携带该接口的服务凭证。</p>

        <h3>请求单点登录跳转</h3>
        <p class="docs-endpoint"><span class="docs-method">POST</span><code>/open/v1/group-buy/shop-sso/launches</code></p>
        <p>店铺工作台传入当前员工的 <code>operatorId</code>、本次登录的 <code>mallSessionId</code> 和所选店铺的 <code>externalShopId</code>。商城运营工作台传入员工与登录标识，并指定 <code>scope</code> 为 <code>MALL_OPERATIONS</code>。</p>
        <p>服务端拿到 <code>launchUrl</code> 后在新标签页打开。一次性跳转凭证有效期为 60 秒。团一团会向商城核验员工身份和当前授权。</p>

        <details>
          <summary>查看店铺跳转请求与响应示例</summary>
          <pre><code>{{ launchExample }}</code></pre>
          <p>成功返回 HTTP 201。下面的链接仅用于说明字段格式。</p>
          <pre><code>{{ responseExample({ launchUrl: 'https://platform.example.com/workspace#launchCode=EXAMPLE', expiresInSeconds: 60 }) }}</code></pre>
        </details>
        <h3>提供店铺目录与商品服务</h3>
        <dl class="docs-pairs">
          <div><dt>授权核验</dt><dd>签发跳转、兑换和工作区请求都要核验。返回 ALLOWED、LOGIN_INVALID 或 SHOP_ACCESS_DENIED。店铺授权返回 VIEW 或 MANAGE、权限及资格版本、店名和资格。商城运营授权仅返回决策及权限版本，勿携带单店权限。</dd></div>
          <div><dt>店铺目录</dt><dd>按 <code>mallId</code> 和 <code>externalShopIds</code> 批量返回店铺编号、名称和拼团资格。</dd></div>
          <div><dt>SKU 搜索</dt><dd>按 <code>externalShopId</code>、关键词及分页游标返回本店可售商品，包含 SKU 编号、名称、价格与状态。</dd></div>
          <div><dt>SKU 复核</dt><dd>按店铺和 <code>skuIds</code> 回传店铺资格、SKU 当前原价和可售状态。每批复核 1 至 100 个不同 SKU。</dd></div>
        </dl>
        <p>商城使用稳定且不复用的店铺编号。授权与商品服务的 <code>externalShopId</code> 和交易接口的 <code>merchantId</code> 使用同一个编号。店铺编号为 1 至 128 个字符，不含控制字符或首尾空白。SKU 编号最长 32 位，以英文字母或数字开头，后续还可使用点、下划线和连字符。</p>
        <p>以下请求均由团一团向商城配置的 HTTPS 地址发送 POST，商城返回 HTTP 200。搜索只返回可售商品。复核须返回店铺资格变更时间，商品不可售时返回 OFF_SHELF、NOT_FOUND、OUT_OF_SCOPE 或 RETRY。可售商品原价以元为单位，范围为 0.01 至 999999.99，最多两位小数。搜索关键词最长 64 个字符，游标最长 256 个字符，每页 1 至 100 条。</p>
        <details v-for="item in serviceExamples" :key="item.title">
          <summary>{{ item.title }} · 请求与响应</summary>
          <pre><code>{{ JSON.stringify(item.request, null, 2) }}</code></pre>
          <pre><code>{{ responseExample(item.result) }}</code></pre>
        </details>

      </section>

      <section id="customer-eligibility" aria-labelledby="docs-customer-eligibility">
        <h2 id="docs-customer-eligibility">用户资格与人群标签</h2>
        <p>商城运营在「商城运营工作台 → 经营设置 → 人群标签」登记标签。日常拼团和商城大促均可多选，默认满足任一标签，也可要求满足全部标签。大促报名店铺继承整场配置。</p>

        <h3>商城提供用户资格查询</h3>
        <p>商城开发者在「我的商城 → 商城接入 → 用户资格查询」配置 HTTPS 地址。活动使用老带新或人群限制时，团一团使用 <code>GET</code> 和查询参数 <code>userId</code> 调用该地址。开启全局或该接口的 Bearer 开关时，请求会携带用户资格查询的服务凭证。</p>
        <pre aria-label="商城用户资格查询响应示例"><code>{{ profileExample }}</code></pre>
        <dl class="docs-pairs">
          <div><dt><code>accountCreatedAt</code></dt><dd>商城账号创建时间，使用带时区偏移的 ISO 8601 时间。老带新校验需要此字段。</dd></div>
          <div><dt><code>completedOrderCount</code></dt><dd>本商城已完成订单总数，非负整数。<code>0</code> 表示零笔，字段缺失表示商城未提供。老带新校验需要此字段。</dd></div>
          <div><dt><code>audienceTagIds</code></dt><dd>用户命中的标签 ID。ID 区分大小写。<code>[]</code> 表示没有命中任何标签，字段缺失或为 <code>null</code> 表示标签资格暂时无法确认。</dd></div>
        </dl>
        <p>三个响应字段均可省略，团一团按活动规则读取需要的数据。同一次试算或新增锁单最多查一次。响应体上限为 512 KiB，超时为 2 秒。</p>

        <h3>商城查询已登记的人群标签</h3>
        <p class="docs-endpoint"><span class="docs-method">GET</span><code>/open/v1/group-buy/audience-tags</code></p>
        <p>商城服务端沿用开放接口接入凭证。团一团通过凭证识别商城并查询其已登记的标签。查询参数均可省略。</p>
        <dl class="docs-pairs">
          <div><dt><code>keyword</code></dt><dd>按标签名称或 ID 搜索，最长 128 字符。</dd></div>
          <div><dt><code>cursor</code></dt><dd>下一页请求使用上一页的 <code>nextCursor</code>，首页省略。<code>nextCursor</code> 为 <code>null</code> 表示已经到末页。</dd></div>
          <div><dt><code>limit</code></dt><dd>每页条数，默认 20，可取 1 至 100。</dd></div>
        </dl>
        <pre aria-label="人群标签列表响应示例"><code>{{ audienceTagsExample }}</code></pre>
        <p><code>tagId</code> 对应资格响应中 <code>audienceTagIds</code> 的元素。<code>enabled</code> 表示标签是否启用，<code>availableToShops</code> 表示是否开放给店铺。无匹配结果时返回空的 <code>items</code>。凭证无效返回 HTTP 401，参数非法返回 HTTP 400，目录暂不可用返回 HTTP 503 和 <code>MALL_AUDIENCE_TAGS_UNAVAILABLE</code>。</p>
      </section>

      <section id="first-team" aria-labelledby="docs-first-team">
        <h2 id="docs-first-team">完成第一笔拼团</h2>
        <p>以清和茶铺的两人团为例，先在店铺工作区选中商品 TEA-001，设置团价 89 元，发布并等到活动开场。以下编号均为示例，联调时请替换为真实返回值。</p>
        <ol class="docs-steps">
          <li><strong>试算与开团</strong><span>用户 user-1001 查看商品，商城调用试算获取活动编号。以 mall-order-001 锁单，保存返回的 teamId、orderId、payDeadline 和 payPrice。</span></li>
          <li><strong>核对付款</strong><span>payPrice 是锁定的拼团商品价。若商城券抵 5 元、运费 6 元，整单应收为 89 − 5 + 6 = 90 元。商城核实渠道收款 90 元后，上报原始付款时间，等待成团。</span></li>
          <li><strong>第二人参团</strong><span>用户 user-1002 使用不同的商城单号和同一 teamId 锁单。商城按第二笔订单独立核对付款并上报。</span></li>
          <li><strong>确认履约</strong><span>商城验签后核对 TEAM_COMPLETED 中的两笔订单，按本地状态分别推进履约。同一事件重复到达时，确认接收且只履约一次。</span></li>
        </ol>
        <h3>第二人参团请求</h3>
        <pre><code>{{ joinExample }}</code></pre>
      </section>

      <section id="trade" aria-labelledby="docs-trade">
        <h2 id="docs-trade">拼团交易</h2>
        <p>商城服务端携带接口密钥调用以下接口。示例按业务场景展示关键响应字段，参团、退单与免拼可分别验证。金额单位为元。</p>
        <dl class="docs-endpoints">
          <div v-for="endpoint in tradeEndpoints" :key="endpoint.path">
            <dt class="docs-endpoint"><span class="docs-method">{{ endpoint.method }}</span><code>{{ endpoint.path }}</code></dt>
            <dd>
              <strong>{{ endpoint.title }}</strong><span>{{ endpoint.detail }}</span>
              <details>
                <summary>查看请求与响应</summary>
                <pre><code>{{ typeof endpoint.request === 'string' ? endpoint.request : JSON.stringify(endpoint.request, null, 2) }}</code></pre>
                <pre><code>{{ responseExample(endpoint.result) }}</code></pre>
              </details>
            </dd>
          </div>
        </dl>

        <p>活动启用了人群限制时，试算展示资格，开团和参团锁单时实时校验。未达到人群条件返回 <code>E0058</code>，人群资格暂不可确认返回 <code>E0059</code>。</p>

        <h3>订单号与通知地址</h3>
        <p><code>outTradeNo</code> 在商城内唯一，长度为 1 至 64 位，首位为英文字母或数字，其余还允许点、下划线和连字符。重试保持原始大小写和下单参数。</p>
        <p>新商城开团传 <code>teamResultCallbackUrl</code>，地址最长 2048 字符，禁止用户信息、查询串和片段。省略时沿用已登记的交易通知地址，未登记则返回 <code>0002</code>。</p>
        <p>参团传入 <code>teamId</code> 或 <code>inviteId</code>，沿用开团时绑定的地址。同一商城按原 <code>outTradeNo</code> 和相同下单参数重试，可回放已有订单结果。</p>
      </section>

      <section id="webhooks" aria-labelledby="docs-webhooks">
        <h2 id="docs-webhooks">结果回调</h2>
        <p>团一团在成团成功或组队超时后，向开团时绑定的 HTTPS 地址推送整团结果。商城以 <code>eventId</code> 幂等处理，并返回 HTTP 2xx 和响应体 <code>success</code> 确认送达。</p>
        <dl class="docs-pairs">
          <div><dt><code>TEAM_COMPLETED</code></dt><dd>按 <code>outTradeNos</code> 为团内已结算订单继续履约。虚拟成团会同时提供 <code>completionMode</code>（<code>VIRTUAL</code>）、<code>realPaidCount</code>（实付人数）和 <code>virtualFilledCount</code>（补足人数）。</dd></div>
          <div><dt><code>ORDER_CLOSE_REQUIRED</code></dt><dd>虚拟成团后，按 <code>outTradeNo</code> 核对未计入履约清单的锁单，未支付则关闭，已支付则退款。</dd></div>
          <div><dt><code>TEAM_TIMEOUT</code></dt><dd>逐笔核对实际支付状态，未支付的关闭订单，已支付的处理退款。</dd></div>
        </dl>

        <details v-for="event in callbackExamples" :key="event.type">
          <summary>{{ event.type }} · 通知示例</summary>
          <pre><code>{{ JSON.stringify(event, null, 2) }}</code></pre>
        </details>
        <h3>如何验签并确认接收</h3>
        <ol class="docs-steps">
          <li><span>保留原始请求体字节。检查 <code>X-GroupBuy-Timestamp</code>（Unix 秒）是否在商城允许的时间窗口内。</span></li>
          <li><span>将回调签名密钥按 Base64 解码。依次拼接时间戳的原始文本、一个换行字节（0x0A）和原始请求体，计算 HMAC-SHA256。使用安全比较函数核对小写十六进制的 <code>X-GroupBuy-Signature</code>。不要重新序列化 JSON。</span></li>
          <li><span>核对 <code>X-GroupBuy-Event-Id</code> 与正文 <code>eventId</code> 一致，并核实商城、店铺与订单归属。验签失败拒绝处理。先持久化事件再确认，重复事件也应正常确认。</span></li>
        </ol>
        <details>
          <summary>Node.js 服务端验签示例</summary>
          <p>在解析 JSON 前保留原始请求体，按商城配置设置可接受的时间偏差（秒）。函数失败返回 null，成功返回已验签的事件。接收端仍需检查店铺和订单归属，并按事件编号幂等入库。</p>
          <a class="docs-register" :href="verificationUrl" download="verify-notification.mjs">下载验签示例</a>
          <pre><code>{{ verificationCode }}</code></pre>
        </details>
        <p>通知最多自动投递 5 次。前四次失败后分别等待至少 30 秒、2 分钟、5 分钟、15 分钟。重试沿用事件编号。不同事件可能乱序到达，退款中、已退款或已关闭的订单必须跳过履约。耗尽后按原单补查，联系平台运营核对投递记录。</p>
      </section>

      <section id="developer-tools" aria-labelledby="docs-tools">
        <h2 id="docs-tools">联调与排查</h2>
        <p>在「我的商城 → 管理接入」使用联调中心。负责人可以分别授予接入配置、接口联调、查看接入日志权限。接入检查不增加审批。</p>
        <ol class="docs-steps">
          <li><strong>查询测试</strong><span>按需测试店铺授权、资料、SKU 搜索、复核和用户资格。仅使用已配置的接口，修改服务配置后请重新测试。响应符合协议不代表用户一定具备参与资格。</span></li>
          <li><strong>测试通知</strong><span>在隔离环境启用 RC2 的 trade-test 接口及 SimulationHandler。单独登记平台已批准的 HTTPS 地址，路径以 /trade/test-notify 结尾。模拟消息使用专用签名和 TEST_ 编号，返回 test-success 只表示测试接收端已确认。切勿将模拟事件转入真实发货或退款流程。</span></li>
          <li><strong>追踪交易</strong><span>按商城订单号、拼团订单号、组队号或事件号查询。试算响应中的 trialRequestId 可原样随开团或参团请求提交，用于关联试算及后续锁单，不参与业务判定。原接口不传仍可正常使用。</span></li>
          <li><strong>排查失败</strong><span>查看三类调用的结果码、耗时及请求编号，按需筛选测试记录。日志默认保留 30 天，早期订单可能只有交易快照。需要重试真实通知时请联系平台运营。</span></li>
        </ol>
      </section>

      <section id="errors" aria-labelledby="docs-errors">
        <h2 id="docs-errors">订单状态与异常处理</h2>
        <p>订单状态与组队状态独立。锁单响应使用 <code>tradeOrderStatus</code>，支付确认与订单补查使用 <code>orderStatus</code>。组队状态 <code>teamStatus</code> 为 0 拼团中、1 已成团、2 失败、3 已成团且有退单。</p>
        <dl class="docs-pairs">
          <div><dt>0 · 待付款</dt><dd>在支付截止时间内发起支付。收到超时通知后先核实渠道付款状态，未付款就关闭订单。</dd></div>
          <div><dt>1 · 已付款</dt><dd>等待成团，暂缓履约。截止前已付款的订单可在补报窗口内按原支付时间确认。</dd></div>
          <div><dt>2 · 已退单，3 · 超时关单</dt><dd>关单后收到有效付款确认，若 refundRequired 为 true，由商城按原支付记录退款。核对本地订单和支付记录，防止重复退款。已退单订单整单退款成功后调用退款结果接口。</dd></div>
          <div><dt>4 · 已成团结算</dt><dd>核实履约清单和商城当前订单状态，再推进履约。</dd></div>
        </dl>
        <h3>常见错误与重试</h3>
        <dl class="docs-pairs">
          <div><dt>0002 · 参数错误</dt><dd>检查必填字段、订单号和开团回调地址，修正后再提交。</dd></div>
          <div><dt>HTTP 401 / E0043 · 商城接口鉴权失败</dt><dd>核对接口密钥和启用状态。不能用回调签名密钥或商城服务凭证调用交易接口。</dd></div>
          <div><dt>E0031 · 正在处理</dt><dd>稍后按原商城订单号和相同参数重试锁单。网络超时先补查，避免创建重复支付。</dd></div>
          <div><dt>E0051 · 订单号冲突</dt><dd>核对原订单所属店铺和下单参数。同一笔交易不要改号重试。</dd></div>
          <div><dt>E0056 · 商城已停用</dt><dd>停止新增锁单，继续核对已有订单和退款。</dd></div>
          <div><dt>E0058 / E0059 · 人群判断</dt><dd>前者为资格不符，后者为暂时无法确认。仅后者在恢复资格查询后重试。</dd></div>
          <div><dt>E2005 / E2007 · 开发者中心密钥操作</dt><dd>版本冲突或操作结果待确认，刷新状态后核对。若生成成功但明文丢失，重新生成并重新部署后再启用。</dd></div>
        </dl>
      </section>
    </div>
  </div>
</template>

<style scoped>
.portal-docs {
  display: grid;
  grid-template-columns: 184px minmax(0, 1fr);
  gap: clamp(28px, 6vw, 88px);
  width: min(1180px, calc(100% - 48px));
  margin: 0 auto;
  padding-block: clamp(32px, 7vw, 88px);
  color: var(--portal-ink);
}

.docs-aside nav {
  position: sticky;
  top: var(--portal-docs-offset, 96px);
  display: grid;
  gap: 4px;
}

.docs-aside h2 {
  margin: 0 0 8px;
  padding-inline: 12px;
  color: var(--portal-muted);
  font-size: 13px;
  font-weight: 600;
}

.docs-aside a {
  display: block;
  padding: 9px 12px;
  border-radius: 8px;
  text-decoration: none;
}

.docs-aside a:hover,
.docs-aside a[aria-current] {
  background: var(--portal-surface);
  color: var(--portal-accent);
}

.docs-intro {
  padding-bottom: 28px;
  border-bottom: 1px solid var(--portal-line);
}

.docs-intro h1 {
  margin: 0;
  font-size: clamp(36px, 6vw, 60px);
  font-weight: 700;
  line-height: 1.12;
  letter-spacing: -.035em;
}

.docs-content p,
.docs-content dd,
.docs-steps span {
  color: var(--portal-muted);
  font-size: 15px;
  line-height: 1.8;
}

.docs-intro p {
  margin: 16px 0 0;
  font-size: 17px;
}

.docs-content section {
  padding-block: 36px;
  border-bottom: 1px solid var(--portal-line);
  scroll-margin-top: var(--portal-docs-offset, 96px);
}

.docs-content section h2 {
  margin: 0 0 14px;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: -.025em;
}

.docs-content h3 {
  margin: 28px 0 10px;
  font-size: 17px;
  font-weight: 650;
}

.docs-content p {
  max-width: 75ch;
  margin: 10px 0;
}

.docs-content code {
  overflow-wrap: anywhere;
  color: var(--portal-ink);
  font-family: "IBM Plex Mono", monospace;
  font-size: .93em;
}

.docs-content pre {
  max-width: 100%;
  margin: 12px 0;
  padding: 17px 18px;
  overflow-x: auto;
  border: 1px solid var(--portal-line);
  border-radius: 12px;
  background: var(--portal-surface);
  line-height: 1.65;
}

.docs-steps {
  display: grid;
  gap: 10px;
  margin: 0 0 18px;
  padding-inline-start: 24px;
  list-style: decimal;
}

.docs-steps li::marker {
  color: var(--portal-accent);
  font-weight: 650;
}

.docs-steps strong,
.docs-endpoints dd strong {
  margin-inline-end: 8px;
}

.docs-endpoints, .docs-pairs {
  margin: 16px 0;
}

.docs-endpoints div, .docs-pairs div {
  padding-block: 12px;
  border-top: 1px solid var(--portal-line);
}

.docs-endpoint {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.docs-content details {
  margin: 8px 0;
  min-width: 0;
}

.docs-content summary {
  color: var(--portal-accent);
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  padding: 6px 0;
  overflow-wrap: anywhere;
}

.docs-content, .docs-content dd, .docs-endpoint code {
  min-width: 0;
  overflow-wrap: anywhere;
}

.docs-content pre code {
  white-space: pre-wrap;
  word-break: break-word;
}

.docs-method {
  flex: 0 0 auto;
  color: var(--portal-accent);
  font-family: "IBM Plex Mono", monospace;
  font-size: 12px;
  font-weight: 650;
}

.docs-pairs dt, .docs-register {
  font-weight: 650;
}

.docs-register {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: 6px;
  color: var(--portal-accent);
  text-decoration: underline;
}

@media (max-width: 720px) {
  .portal-docs {
    grid-template-columns: minmax(0, 1fr);
    width: calc(100% - 36px);
    gap: 22px;
  }
  .docs-aside nav {
    position: static;
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
  }
  .docs-aside h2 {
    margin: 0;
    padding-inline: 0 6px;
  }
  .docs-aside a {
    padding: 7px 8px;
  }
}
</style>
