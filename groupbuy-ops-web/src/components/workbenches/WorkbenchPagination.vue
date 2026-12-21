<script setup lang="ts">
import Button from '../ui/Button.vue'

defineProps<{ page: number; hasMore: boolean; busy?: boolean }>()
defineEmits<{ change: [page: number] }>()
</script>

<template>
  <footer v-if="page > 1 || hasMore" class="wb-pagination" aria-label="列表分页">
    <span>第 {{ page }} 页</span>
    <Button variant="secondary" :disabled="busy || page <= 1" @click="$emit('change', page - 1)">上一页</Button>
    <Button variant="secondary" :disabled="busy || !hasMore" @click="$emit('change', page + 1)">下一页</Button>
  </footer>
</template>
