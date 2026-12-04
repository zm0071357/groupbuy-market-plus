<script setup lang="ts">
import { watch } from 'vue'
import { RouterView, useRouter } from 'vue-router'
import { useSessionStore } from './stores/session'

const session = useSessionStore()
const router = useRouter()

watch(() => session.token, (token, previousToken) => {
  if (previousToken && !token && router.currentRoute.value.name !== 'login') {
    void router.replace({ name: 'login' })
  }
})
</script>

<template>
  <RouterView />
</template>
