<script setup lang="ts">
import { RouterLink, useRouter } from 'vue-router'
import BrandMark from '../components/BrandMark.vue'
import { clearSession } from '../session'

const router = useRouter()
function loginAgain() {
  clearSession()
  void router.replace({ name: 'login' })
}
</script>

<template>
  <main class="session-frame">
    <section class="session-sheet sheet">
      <BrandMark />
      <h1 tabindex="-1">暂时无法连接商家服务</h1>
      <p>请重试连接或重新登录。</p>
      <div class="actions">
        <RouterLink :to="{ name: 'applications' }" class="button button-primary">重试连接</RouterLink>
        <button type="button" class="button button-secondary" @click="loginAgain">重新登录</button>
      </div>
    </section>
  </main>
</template>
