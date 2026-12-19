<script setup lang="ts">
import type { Component } from 'vue'
import { RouterLink } from 'vue-router'
import { UserRound } from 'lucide-vue-next'

defineProps<{
  label: string
  groups: ReadonlyArray<{
    label: string
    items: ReadonlyArray<{ name: string; label: string; icon: Component; current?: boolean }>
  }>
}>()

const emit = defineEmits<{ select: [] }>()
</script>

<template>
  <nav class="navigation-stack" :aria-label="label">
    <section v-for="group in groups" :key="group.label" class="navigation-group" :aria-label="group.label">
      <div class="navigation-label">{{ group.label }}</div>
      <RouterLink
        v-for="link in group.items" :key="link.name" :to="{ name: link.name }"
        class="navigation-link" :class="{ 'navigation-current': link.current }"
        :aria-current="link.current ? 'page' : undefined" @click="emit('select')"
      >
        <component :is="link.icon" :size="18" aria-hidden="true" />
        <span>{{ link.label }}</span>
      </RouterLink>
    </section>
    <RouterLink :to="{ name: 'account' }" class="navigation-link" @click="emit('select')">
      <UserRound :size="18" aria-hidden="true" />
      <span>我的账号</span>
    </RouterLink>
  </nav>
</template>
