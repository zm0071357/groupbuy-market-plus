<script setup lang="ts">
import { ArrowUpRight } from 'lucide-vue-next'
import { useRoute } from 'vue-router'

const route = useRoute()
const sections = [
  { id: 'quickstart', title: '快速接入' },
  { id: 'services', title: '授权与商品' },
  { id: 'customer-eligibility', title: '用户资格与人群标签' },
  { id: 'trade', title: '拼团交易' },
  { id: 'webhooks', title: '结果回调' },
]

const tradeEndpoints = [
  { method: 'POST', path: '/index/calc', title: '商品页试算', detail: '获取活动编号、档位价格和可参与组队。' },
  { method: 'POST', path: '/trade/lock_order', title: '开团或参团锁单', detail: '返回组队编号、拼团订单编号、实付金额和支付截止时间。' },
  { method: 'POST', path: '/trade/settle_order', title: '支付结果上报', detail: '确认渠道付款后，上报商城单号、实付金额和原始支付时间。' },
  { method: 'GET', path: '/trade/skip_group/balance', title: '查询免拼机会', detail: '传入查询参数 userId，查看商城开关、获取门槛、可用次数和距下次获得机会所需的订单数。' },
  { method: 'POST', path: '/trade/skip_group', title: '付款后免拼', detail: '普通团仅团长一人锁单且已付款时，在组队有效期内传入 merchantId、userId 和 outTradeNo，消耗一次机会按原订单实付价成团。重复申请成功的同一笔订单不会再次扣减。' },
  { method: 'GET', path: '/trade/orders/{outTradeNo}', title: '订单补查', detail: '通过查询参数 merchantId 指定店铺，查询订单、组队和退款状态。' },
  { method: 'POST', path: '/trade/refund_order', title: '退单', detail: '按店铺、用户和商城单号处理拼团侧退单，资金退款由商城执行。' },
  { method: 'POST', path: '/trade/team_progress/{teamId}', title: '查询组队', detail: '通过查询参数 merchantId 指定店铺，查询组队状态、人数和截止时间。' },
  { method: 'POST', path: '/trade/invite', title: '生成邀请码', detail: '传入 merchantId、userId 和 teamId，为团内成员生成邀请码。' },
]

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

const lockExample = JSON.stringify({
  merchantId: 'qinghe-01',
  userId: 'user-1001',
  goodsId: 'TEA-001',
  activityId: 100123,
  outTradeNo: 'mall-order-001',
  teamResultCallbackUrl: 'https://mall.example.com/webhooks/groupbuy',
}, null, 2)

const callbackExample = JSON.stringify({
  eventId: 'MALL_TEAM:TEAM123',
  type: 'TEAM_TIMEOUT',
  mallId: '1000000001',
  merchantId: 'qinghe-01',
  activityId: 100123,
  teamId: 'TEAM123',
  outTradeNos: ['mall-order-001'],
}, null, 2)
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
            <strong>发起服务端请求</strong>
            <span>使用平台提供的 API 地址，带上商城接入凭证调用开放接口。密钥只存放在商城服务端。</span>
          </li>
        </ol>
        <pre aria-label="开放接口请求头"><code>Authorization: Bearer &lt;商城接入凭证&gt;
Content-Type: application/json</code></pre>
        <p>普通接口使用 JSON 响应。<code>code</code> 为 <code>0000</code> 表示成功，<code>info</code> 为说明，<code>data</code> 为业务数据。</p>
        <RouterLink class="docs-register" to="/register">快速注册 <ArrowUpRight :size="16" aria-hidden="true" /></RouterLink>
      </section>

      <section id="services" aria-labelledby="docs-services">
        <h2 id="docs-services">授权与商品</h2>
        <p>在「我的商城」维护授权核验、店铺资料、SKU 搜索和 SKU 复核地址。开启商城全局开关或接口的 Bearer 开关后，团一团调用时会携带该接口的服务凭证。</p>

        <h3>请求单点登录跳转</h3>
        <p class="docs-endpoint"><span class="docs-method">POST</span><code>/open/v1/group-buy/shop-sso/launches</code></p>
        <p>店铺工作台传入当前员工的 <code>operatorId</code>、本次登录的 <code>mallSessionId</code> 和所选店铺的 <code>externalShopId</code>。商城运营工作台传入员工与登录标识，并指定 <code>scope</code> 为 <code>MALL_OPERATIONS</code>。</p>
        <p>服务端拿到 <code>launchUrl</code> 后在新标签页打开。一次性跳转凭证有效期为 60 秒。团一团会向商城核验员工身份和当前授权。</p>

        <h3>提供店铺目录与商品服务</h3>
        <dl class="docs-pairs">
          <div><dt>店铺目录</dt><dd>按 <code>mallId</code> 和 <code>externalShopIds</code> 批量返回店铺编号、名称和拼团资格。</dd></div>
          <div><dt>SKU 搜索</dt><dd>按 <code>externalShopId</code>、关键词及分页游标返回本店可售商品，包含 SKU 编号、名称、价格与状态。</dd></div>
          <div><dt>SKU 复核</dt><dd>按店铺和 <code>skuIds</code> 回传店铺资格、SKU 当前原价和可售状态。每批复核 1 至 100 个不同 SKU。</dd></div>
        </dl>
        <p>商城使用稳定且不复用的店铺编号。授权与商品服务的 <code>externalShopId</code> 和交易接口的 <code>merchantId</code> 使用同一个编号。</p>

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

      <section id="trade" aria-labelledby="docs-trade">
        <h2 id="docs-trade">拼团交易</h2>
        <p>商城根据试算结果展示活动和团价，开团或参团时调用锁单接口。按锁单返回的 <code>payPrice</code> 收款，确认支付后向团一团上报。</p>
        <dl class="docs-endpoints">
          <div v-for="endpoint in tradeEndpoints" :key="endpoint.path">
            <dt class="docs-endpoint"><span class="docs-method">{{ endpoint.method }}</span><code>{{ endpoint.path }}</code></dt>
            <dd><strong>{{ endpoint.title }}</strong><span>{{ endpoint.detail }}</span></dd>
          </div>
        </dl>

        <p>活动启用了人群限制时，试算展示资格，开团和参团锁单时实时校验。未达到人群条件返回 <code>E0058</code>，人群资格暂不可确认返回 <code>E0059</code>。</p>

        <h3>开团锁单请求示例</h3>
        <pre aria-label="开团锁单 JSON 请求示例"><code>{{ lockExample }}</code></pre>
        <p>首笔锁单提交整团结果的 HTTPS 回调地址。参团传入 <code>teamId</code> 或 <code>inviteId</code>，沿用开团时绑定的地址。同一商城按原 <code>outTradeNo</code> 和相同下单参数重试，可回放已有订单结果。</p>
      </section>

      <section id="webhooks" aria-labelledby="docs-webhooks">
        <h2 id="docs-webhooks">结果回调</h2>
        <p>团一团在成团成功或组队超时后，向开团时绑定的 HTTPS 地址推送整团结果。商城以 <code>eventId</code> 幂等处理，并返回 HTTP 2xx 和响应体 <code>success</code> 确认送达。</p>
        <dl class="docs-pairs">
          <div><dt><code>TEAM_COMPLETED</code></dt><dd>按 <code>outTradeNos</code> 为团内已结算订单继续履约。虚拟成团会同时提供 <code>completionMode</code>（<code>VIRTUAL</code>）、<code>realPaidCount</code>（实付人数）和 <code>virtualFilledCount</code>（补足人数）。</dd></div>
          <div><dt><code>ORDER_CLOSE_REQUIRED</code></dt><dd>虚拟成团后，按 <code>outTradeNo</code> 核对未计入履约清单的锁单，未支付则关闭，已支付则退款。</dd></div>
          <div><dt><code>TEAM_TIMEOUT</code></dt><dd>逐笔核对实际支付状态，未支付的关闭订单，已支付的处理退款。</dd></div>
        </dl>

        <h3>组队超时通知示例</h3>
        <pre aria-label="组队超时通知 JSON 示例"><code>{{ callbackExample }}</code></pre>
        <p>验签使用独立的回调密钥以及 <code>X-GroupBuy-Timestamp</code>、<code>X-GroupBuy-Event-Id</code>、<code>X-GroupBuy-Signature</code>。签名输入为时间戳、换行和原始请求体，算法为 HMAC-SHA256，输出十六进制。商城同时核对时间窗口和事件编号。</p>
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
