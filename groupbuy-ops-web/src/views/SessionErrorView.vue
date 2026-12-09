<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
import BrandMark from '../components/BrandMark.vue'
import Button from '../components/ui/Button.vue'

const router = useRouter()
const route = useRoute()
</script>

<template>
  <main class="session-page">
    <BrandMark />
    <h1>暂时无法连接开放平台</h1>
    <p>请检查网络连接，然后重新加载当前会话。</p>
    <Button @click="router.replace({ name: 'home', query: { redirect: route.query.redirect } })">重新连接</Button>
  </main>
</template>
