<script setup lang="ts">
import { ChevronDown } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
</script>

<template>
  <section class="portal-faq portal-wrap" aria-labelledby="faq-title">
    <h1 id="faq-title">常见问题</h1>

    <details>
      <summary>商城开发者怎么登录团一团？ <ChevronDown aria-hidden="true" /></summary>
      <div class="faq-answer">
        <p>在团一团开放平台用注册邮箱登录。登录后在「我的申请」查看审核进度，商城开通后在「我的商城」管理接入。受邀成员用受邀邮箱登录并接受邀请。</p>
      </div>
    </details>

    <details>
      <summary>商城审核通过后要配置什么？ <ChevronDown aria-hidden="true" /></summary>
      <div class="faq-answer">
        <p>先到「我的商城 → 管理接入」签发接口密钥，生成独立回调签名密钥，部署验签并手动启用。再按使用场景配置店铺授权核验、店铺资料、SKU 搜索、SKU 复核和用户资格查询。有效开启 Bearer 的接口需各自配置服务凭证。接口密钥只展示一次，请保存到商城服务端。</p>
        <RouterLink :to="{ name: 'portal-docs', hash: '#quickstart' }">查看快速接入</RouterLink>
      </div>
    </details>

    <details>
      <summary>使用 SDK 后还需要自己处理订单吗？ <ChevronDown aria-hidden="true" /></summary>
      <div class="faq-answer">
        <p>需要。SDK 负责协议、验签和分发，商城负责核实付款、可靠保存通知、按订单幂等履约或退款。标准配置只影响选中的服务，已有团的交易通知仍发送到开团时绑定的地址。</p>
        <RouterLink :to="{ name: 'portal-docs', hash: '#java-sdk' }">查看 SDK 接入说明</RouterLink>
      </div>
    </details>

    <details>
      <summary>接口密钥、服务凭证和回调密钥有什么区别？ <ChevronDown aria-hidden="true" /></summary>
      <div class="faq-answer">
        <p><strong>接口密钥</strong>由团一团签发，商城用它调用团一团。<strong>服务凭证</strong>由商城提供，团一团在商城全局或接口开启 Bearer 时发送。开发者在「服务凭证」输入框填写令牌本身，团一团会添加 <code>Bearer</code> 前缀。<strong>回调签名密钥</strong>用于商城验签。负责人可以单独授予「管理回调密钥」权限。生成后先保存和部署，再手动启用。</p>
        <RouterLink :to="{ name: 'portal-docs', hash: '#credentials' }">查看凭证与轮换说明</RouterLink>
      </div>
    </details>

    <details>
      <summary>商城运营和店铺员工怎么进入工作台？ <ChevronDown aria-hidden="true" /></summary>
      <div class="faq-answer">
        <p>员工先登录自己商城的后台，再点击商城接入的入口单点登录。商城运营从商城级入口进入，店铺员工从具体店铺的入口进入。商城开发者负责接入跳转和授权核验。</p>
        <RouterLink :to="{ name: 'portal-docs', hash: '#services' }">查看单点登录接口</RouterLink>
      </div>
    </details>

    <details>
      <summary>团一团怎么知道要进哪个工作台？ <ChevronDown aria-hidden="true" /></summary>
      <div class="faq-answer">
        <p>商城根据员工点击的入口发起跳转。申请进入商城运营工作台时传 <code>scope: "MALL_OPERATIONS"</code>，进入某家店铺的工作台时传该店的 <code>externalShopId</code>。团一团再向商城核验该员工是否有对应权限。</p>
        <RouterLink :to="{ name: 'portal-docs', hash: '#services' }">查看单点登录请求参数</RouterLink>
      </div>
    </details>
  </section>
</template>

<style scoped>
.portal-faq {
  max-width: 760px;
  padding-block: clamp(40px, 7vw, 80px);
}
.portal-faq h1 {
  margin: 0 0 24px;
  font-size: clamp(30px, 4vw, 44px);
  line-height: 1.2;
}
.portal-faq details {
  border-top: 1px solid var(--portal-line);
}
.portal-faq details:last-child {
  border-bottom: 1px solid var(--portal-line);
}
.portal-faq summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-block: 17px;
  font-size: 17px;
  font-weight: 650;
  cursor: pointer;
  list-style: none;
}
.portal-faq summary::-webkit-details-marker {
  display: none;
}
.portal-faq summary svg {
  flex: none;
  width: 18px;
  height: 18px;
}
.portal-faq details[open] summary svg {
  transform: rotate(180deg);
}
.portal-faq summary:hover,
.faq-answer a {
  color: var(--portal-accent);
}
.portal-faq summary:focus-visible,
.faq-answer a:focus-visible {
  outline: 2px solid var(--portal-accent);
  outline-offset: 3px;
}
.faq-answer {
  padding-block: 0 18px;
  color: var(--portal-muted);
  line-height: 1.7;
}
.faq-answer p {
  margin: 0;
}
.faq-answer a {
  display: inline-block;
  margin-top: 8px;
  text-underline-offset: 3px;
}
.faq-answer code {
  overflow-wrap: anywhere;
}
</style>
