<script setup lang="ts">
import { ArrowRight, CalendarRange, ShoppingBag, Store } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'

const products = [
  { title: '店铺日常拼团', icon: Store, description: '店员从商城后台授权进入本店工作区，选择 SKU，配置玩法、价格和排期。团一团在开场前复核商品，并按确认后的活动价格执行。' },
  { title: '商城大促', icon: CalendarRange, description: '商城设定活动排期和报名规则，店铺逐 SKU 报名，商城审核。团一团复核已批准的方案并按排期生效，商城运营可以查看报名、组队与订单结果。' },
  { title: '拼团交易对接', icon: ShoppingBag, description: '商城服务端调用试算与锁单，按锁定金额收款并上报支付结果。团一团判断组队结果并回调，商城根据实际支付状态履约、关单或退款。' },
]
</script>

<template>
  <main class="portal-wrap portal-product">
    <header class="portal-page-heading">
      <h1>产品介绍</h1>
      <p>从店铺发起活动，到消费者成团，在原商城完成拼团交易。</p>
    </header>
    <section class="portal-product-list" aria-label="拼团能力">
      <article v-for="product in products" :key="product.title">
        <component :is="product.icon" :size="27" :stroke-width="1.65" aria-hidden="true" />
        <h2>{{ product.title }}</h2>
        <p>{{ product.description }}</p>
      </article>
    </section>
    <section class="portal-product-scope" aria-labelledby="portal-scope-title">
      <h2 id="portal-scope-title">接入后的业务分工</h2>
      <dl>
        <div><dt>商城</dt><dd>管理账号、店铺、商品与库存，负责下单、收款、退款和履约。</dd></div>
        <div><dt>团一团</dt><dd>托管拼团活动与报名，负责价格试算、组队名额、锁单、拼团结算和结果通知。</dd></div>
      </dl>
      <RouterLink class="portal-button portal-solid" :to="{ name: 'portal-docs' }">查看 API 文档 <ArrowRight :size="17" aria-hidden="true" /></RouterLink>
    </section>
  </main>
</template>
