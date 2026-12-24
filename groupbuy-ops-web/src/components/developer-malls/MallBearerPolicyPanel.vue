<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import type { MallServicesApi } from '../../api/mall-services'
import Button from '../ui/Button.vue'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ api: MallServicesApi; titleTag: 'h2' | 'h3'; mallId: string }>()
const saved = defineModel<boolean | null>({ required: true })
const enabled = ref(false)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref(false)
let request: AbortController | undefined

function resetFeedback() {
  error.value = ''
  success.value = false
}

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  resetFeedback()
  try {
    const result = await props.api.getBearerPolicy(props.mallId, current.signal)
    if (current.signal.aborted) return
    saved.value = enabled.value = result.globalEnabled
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, '加载 Bearer 设置失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

async function save() {
  if (saved.value === null || saving.value || enabled.value === saved.value) return
  const current = new AbortController()
  request = current
  saving.value = true
  resetFeedback()
  try {
    const result = await props.api.saveBearerPolicy(props.mallId, enabled.value, current.signal)
    if (current.signal.aborted) return
    saved.value = enabled.value = result.globalEnabled
    success.value = true
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, '保存 Bearer 设置失败，请重试。')
  } finally {
    if (request === current) saving.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="developer-section" aria-labelledby="mall-bearer-policy-title">
    <div class="developer-settings">
      <div class="developer-section-copy">
        <component :is="titleTag" id="mall-bearer-policy-title">Bearer 凭证设置</component>
        <p id="mall-bearer-policy-description">
          全局开启后，已配置的接口需要分别填写凭证。关闭全局开关后，按各接口的设置发送凭证。
        </p>
      </div>
      <p v-if="loading" class="developer-row-meta" role="status">正在加载 Bearer 设置…</p>
      <div v-else-if="saved === null" class="developer-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load">重试</Button></div>
      </div>
      <form v-else class="developer-form" :aria-busy="saving" @submit.prevent="save" @input="resetFeedback">
        <label class="field-label developer-bearer-toggle">
          <input v-model="enabled" class="developer-bearer-switch" type="checkbox" role="switch"
            :disabled="saving" aria-describedby="mall-bearer-policy-description" />
          全局开启
        </label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="developer-feedback" role="status">Bearer 设置已保存。</p>
        <div class="developer-actions">
          <Button type="submit" :disabled="saving || enabled === saved">{{ saving ? '正在保存…' : '保存 Bearer 设置' }}</Button>
        </div>
      </form>
    </div>
  </section>
</template>
