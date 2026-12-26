<script setup lang="ts">
import { ArrowDownRight, ArrowRight, Check, CircleUserRound, CodeXml, FileText, KeyRound, ListChecks } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'

const steps = [
  { title: '提交申请', description: '注册开发者账号，填写商城资料。', icon: FileText },
  { title: '审核启用', description: '运营审核通过后，平台自动登记并启用商城。', icon: ListChecks },
  { title: '获取密钥', description: '签发接口密钥，部署并启用回调签名密钥。', icon: KeyRound },
  { title: '接口联调', description: '对接试算、锁单、支付结果上报和回调。', icon: CodeXml },
]
</script>

<template>
  <main class="portal-wrap portal-home">
    <section class="portal-hero" aria-labelledby="portal-title">
      <div class="portal-hero-copy">
        <h1 id="portal-title">为你的商城<br />接入<span>拼团营销</span></h1>
        <p>一次接入，旗下店铺就能发起日常拼团、报名商城大促。消费者在原商城开团、参团和支付。</p>
        <div class="portal-hero-actions">
          <RouterLink class="portal-button portal-solid" :to="{ name: 'register' }">快速注册 <ArrowRight :size="18" aria-hidden="true" /></RouterLink>
          <RouterLink class="portal-button portal-outline" :to="{ name: 'portal-docs' }">查看 API 文档</RouterLink>
        </div>
      </div>

      <div class="portal-hero-visual" aria-hidden="true">
        <div class="portal-visual-top"><span>拼团交易</span><ArrowDownRight :size="25" /></div>
        <div class="portal-visual-flow">
          <div class="portal-flow-start"><span>发起拼团</span><strong>3 人团</strong></div>
          <div class="portal-flow-track">
            <span><CircleUserRound :size="31" /></span>
            <span><CircleUserRound :size="31" /></span>
            <span><CircleUserRound :size="31" /></span>
          </div>
          <div class="portal-flow-result"><Check :size="17" /> 拼团成功</div>
        </div>
        <div class="portal-visual-bottom"><span>开团锁单</span><span>支付结算</span><span>结果回调</span></div>
      </div>
    </section>

    <section class="portal-steps" aria-labelledby="portal-steps-title">
      <div class="portal-section-heading">
        <h2 id="portal-steps-title">从申请到接入</h2>
        <RouterLink :to="{ name: 'portal-product' }">了解产品 <ArrowRight :size="16" aria-hidden="true" /></RouterLink>
      </div>
      <ol class="portal-step-list">
        <li v-for="step in steps" :key="step.title">
          <component :is="step.icon" :size="22" :stroke-width="1.75" aria-hidden="true" />
          <h3>{{ step.title }}</h3>
          <p>{{ step.description }}</p>
        </li>
      </ol>
    </section>
  </main>
</template>
