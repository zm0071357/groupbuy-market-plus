<script setup lang="ts">
import { computed } from 'vue'
import { useSessionStore } from '../stores/session'
import { ROLE_LABELS } from '../api/ops'
import { ALL_NAVIGATION, canAccessNavigation } from '../system-navigation'

const session = useSessionStore()
const canAccessWorkbench = computed(() => ALL_NAVIGATION.some(link => canAccessNavigation(link, session.hasPermission)))
</script>

<template>
  <section class="account-view">
    <h1>我的账号</h1>
    <dl v-if="session.user" class="account-details">
      <div><dt>显示名称</dt><dd>{{ session.user.displayName }}</dd></div>
      <div><dt>登录名</dt><dd class="technical-id">{{ session.user.username }}</dd></div>
      <div><dt>角色</dt><dd>{{ session.user.roles.map(code => ROLE_LABELS[code]).join('、') || '—' }}</dd></div>
    </dl>
    <p v-if="!canAccessWorkbench" class="account-note">当前账号暂无已授权的工作台功能。若需要开通权限，请联系超级管理员。</p>
  </section>
</template>
