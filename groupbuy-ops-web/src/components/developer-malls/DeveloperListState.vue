<script setup lang="ts">
import Button from '../ui/Button.vue'

defineProps<{
  count: number
  loading: boolean
  error: string
  after: string | null
  empty: string
}>()
defineEmits<{ refresh: [], more: [] }>()
</script>

<template>
  <div :aria-busy="loading">
    <slot v-if="count" />
    <p v-if="loading" class="developer-list-state" role="status">正在加载…</p>
    <div v-else-if="error" class="developer-list-state">
      <p class="form-error" role="alert">{{ error }}</p>
      <Button variant="secondary" @click="after ? $emit('more') : $emit('refresh')">重试</Button>
    </div>
    <p v-else-if="!count" class="developer-list-state">{{ empty }}</p>
    <div v-else-if="after" class="workflow-actions developer-list-state">
      <Button variant="secondary" @click="$emit('more')">加载更多</Button>
    </div>
  </div>
</template>
