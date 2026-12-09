<script setup lang="ts">
import { nextTick, watch } from 'vue'
import { RouterView, useRouter } from 'vue-router'
import { useSessionStore } from './stores/session'

const session = useSessionStore()
const router = useRouter()

watch(() => session.expired, (expired) => {
  const current = router.currentRoute.value
  if (expired && current.meta.authenticated) {
    void router.replace({ name: 'login', query: { redirect: current.fullPath } })
  }
})

watch(() => router.currentRoute.value.path, async () => {
  if (!router.currentRoute.value.meta.merchantOnboarding) return
  await nextTick()
  document.querySelector<HTMLElement>('#content h1')?.focus()
})
</script>

<template>
  <RouterView />
</template>
