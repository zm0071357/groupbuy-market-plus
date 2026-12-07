<script setup lang="ts">
import { ArrowLeft, ArrowRight, LoaderCircle } from 'lucide-vue-next'
import Button from '../ui/Button.vue'

defineProps<{
  loading: boolean
  error: string
  count: number
  page: number
  hasNext: boolean
  empty: string
}>()
defineEmits<{ retry: []; previous: []; next: [] }>()
</script>

<template>
  <section class="workflow-panel" :aria-busy="loading">
    <div v-if="$slots.filters" class="workflow-filters">
      <slot name="filters" />
    </div>
    <p v-if="loading" class="workflow-state" role="status">
      <LoaderCircle :size="20" class="spinner" aria-hidden="true" /> 正在加载
    </p>
    <div v-else-if="error" class="workflow-state">
      <p class="form-error" role="alert">{{ error }}</p>
      <Button variant="secondary" @click="$emit('retry')">重试</Button>
    </div>
    <p v-else-if="count === 0" class="workflow-state">{{ empty }}</p>
    <div v-else class="workflow-table-frame" tabindex="0" role="region" aria-label="结果列表">
      <slot />
    </div>
    <footer v-if="!loading && !error && (count || page > 1)" class="workflow-pagination">
      <span>第 {{ page }} 页 · 本页 {{ count }} 条</span>
      <div v-if="page > 1 || hasNext" class="workflow-actions">
        <Button variant="secondary" :disabled="page === 1" @click="$emit('previous')">
          <ArrowLeft :size="14" aria-hidden="true" /> 上一页
        </Button>
        <Button variant="secondary" :disabled="!hasNext" @click="$emit('next')">
          下一页 <ArrowRight :size="14" aria-hidden="true" />
        </Button>
      </div>
    </footer>
  </section>
</template>
