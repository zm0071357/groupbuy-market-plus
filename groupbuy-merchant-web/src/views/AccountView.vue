<script setup lang="ts">
import { currentUser } from '../session'
</script>

<template>
  <section aria-labelledby="account-title" class="narrow-content">
    <header class="page-heading"><h1 id="account-title" tabindex="-1">我的账号</h1></header>
    <dl class="detail-grid sheet">
      <div><dt>登录邮箱</dt><dd>{{ currentUser?.email }}</dd></div>
      <div v-if="currentUser?.role === 'MALL_DEVELOPER'"><dt>账号类型</dt><dd>商城开发者</dd></div>
    </dl>
  </section>
</template>
