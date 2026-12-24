<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { OpsApiError, opsApi, type InternalDeveloperOption } from '../../api/ops'
import Button from '../ui/Button.vue'

const ownerAccountId = defineModel<number | null>({ required: true })
defineProps<{ disabled: boolean; error: string }>()

const search = ref('')
const retry = ref(0)
const accounts = ref<InternalDeveloperOption[]>([])
const selected = ref<InternalDeveloperOption>()
const loading = ref(true)
const loadError = ref('')

const options = computed(() => {
  const current = selected.value
  return current && !accounts.value.some(account => account.id === current.id)
    ? [current, ...accounts.value] : accounts.value
})

watch(ownerAccountId, (id) => {
  selected.value = options.value.find(account => account.id === id)
})

watch([search, retry], ([query], old, onCleanup) => {
  const request = new AbortController()
  loading.value = true
  loadError.value = ''
  accounts.value = []
  const delay = old?.[0] !== undefined && query !== old[0] ? 250 : 0
  const timer = setTimeout(async () => {
    try {
      const results = await opsApi.listInternalDevelopers(query.trim(), request.signal)
      if (!request.signal.aborted) accounts.value = results
    } catch (failure) {
      if (!request.signal.aborted) {
        loadError.value = failure instanceof OpsApiError ? failure.message : '无法加载内部开发者，请重试。'
      }
    } finally {
      if (!request.signal.aborted) loading.value = false
    }
  }, delay)
  onCleanup(() => {
    clearTimeout(timer)
    request.abort()
  })
}, { immediate: true })
</script>

<template>
  <fieldset class="owner-picker" :disabled="disabled">
    <legend class="field-label">首任负责人</legend>
    <label for="mall-owner-search" class="sr-only">搜索内部开发者</label>
    <input
      id="mall-owner-search" v-model="search" type="search" class="field-input"
      maxlength="100" placeholder="搜索用户名或显示名称" autocomplete="off"
    />
    <label class="sr-only" for="mall-owner">选择首任负责人</label>
    <select
      id="mall-owner" v-model="ownerAccountId" class="field-input"
      :disabled="loading || !!loadError || !options.length"
      :aria-invalid="!!error" :aria-describedby="error ? 'mall-owner-error' : 'mall-owner-status'"
      aria-required="true"
    >
      <option :value="null" disabled>请选择内部开发者</option>
      <option v-for="account in options" :key="account.id" :value="account.id">
        {{ account.displayName }}（{{ account.username }}）
      </option>
    </select>
    <div v-if="loadError" class="owner-retry" role="alert">
      <span>{{ loadError }}</span>
      <Button variant="secondary" @click="retry++">重试</Button>
    </div>
    <p v-else id="mall-owner-status" class="owner-status" role="status">
      <template v-if="loading">正在加载内部开发者…</template>
      <template v-else-if="!accounts.length">
        {{ search.trim() ? '没有匹配的内部开发者。' : '暂无可选的内部开发者，请先在用户管理中开通账号。' }}
      </template>
    </p>
    <p v-if="error" id="mall-owner-error" class="form-error" role="alert">{{ error }}</p>
  </fieldset>
</template>

<style scoped>
.owner-picker { display: grid; min-width: 0; gap: .375rem; margin: 0; padding: 0; border: 0; }
.owner-picker legend { margin-bottom: .375rem; }
.owner-status, .owner-retry { margin: 0; color: var(--muted-foreground); font-size: .875rem; overflow-wrap: anywhere; }
.owner-status:empty { display: none; }
.owner-retry { display: flex; align-items: center; justify-content: space-between; gap: .5rem; }
</style>
