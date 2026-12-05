<script setup lang="ts">
import brandMarkUrl from '../assets/tuan-yituan.svg?no-inline'
</script>

<template>
  <img class="brand-mark" :src="brandMarkUrl" width="32" height="32" alt="" />
</template>

<style scoped>
.brand-mark {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
}
</style>
