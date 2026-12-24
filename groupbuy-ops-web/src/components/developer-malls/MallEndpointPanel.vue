<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import type { MallEndpointConfig, MallEndpointKind, MallServicesApi } from '../../api/mall-services'
import Button from '../ui/Button.vue'
import MallEndpointFields from './MallEndpointFields.vue'
import { createEndpointDraft, hasEndpointEdits, validateEndpointConfiguration } from './endpoint-configuration'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ api: MallServicesApi; titleTag: 'h2' | 'h3'; mallId: string; kind: MallEndpointKind; globalEnabled: boolean | null }>()
const { title, urlLabel, panelId, description } = {
  shopAuthorization: {
    title: '店铺授权核验',
    urlLabel: '核验地址',
    panelId: 'mall-shop-auth',
    description: '团一团在处理店铺业务请求前，通过此接口核对员工登录、店铺权限和拼团资格。',
  },
  shopDirectory: {
    title: '店铺资料服务',
    urlLabel: '查询地址',
    panelId: 'mall-shop-directory',
    description: '提供已关联店铺的名称和拼团资格，供商城运营查看。',
  },
  customerProfile: {
    title: '用户资格查询',
    urlLabel: '查询地址',
    panelId: 'mall-customer-profile',
    description: '团一团通过此接口查询用户注册时间、已完成订单数与人群标签，按活动设置校验参与资格。',
  },
}[props.kind]
const saved = ref<MallEndpointConfig>()
const draft = ref(createEndpointDraft())
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref('')
let request: AbortController | undefined

const dirty = computed(() => hasEndpointEdits(draft.value, saved.value))

function assign(config: MallEndpointConfig) {
  saved.value = config
  draft.value = createEndpointDraft(config)
}

function resetFeedback() {
  error.value = ''
  success.value = ''
}

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  resetFeedback()
  try {
    const config = await props.api.getMallEndpoint(props.mallId, props.kind, current.signal)
    if (!current.signal.aborted) assign(config)
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, `加载${title}配置失败，请重试。`)
  } finally {
    if (request === current) loading.value = false
  }
}

async function save() {
  if (!saved.value || props.globalEnabled === null || saving.value || !dirty.value) return
  resetFeedback()
  error.value = validateEndpointConfiguration(draft.value, saved.value, props.globalEnabled, urlLabel)
  if (error.value) return

  const current = new AbortController()
  request = current
  saving.value = true
  const { url, credential, bearerEnabled } = draft.value

  try {
    const config = await props.api.saveMallEndpoint(
      props.mallId, props.kind, { url, bearerEnabled, credential: credential || undefined }, current.signal,
    )
    if (current.signal.aborted) return
    assign(config)
    success.value = `${title}配置已保存。`
  } catch (failure) {
    if (!current.signal.aborted) error.value = developerMallError(failure, `保存${title}配置失败，请重试。`)
  } finally {
    if (request === current) saving.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="developer-section" :aria-labelledby="panelId + '-title'">
    <div class="developer-settings">
      <div class="developer-section-copy">
        <component :is="titleTag" :id="panelId + '-title'">{{ title }}</component>
        <p>{{ description }}</p>
      </div>
      <p v-if="loading" class="developer-row-meta" role="status">正在加载{{ title }}配置…</p>
      <div v-else-if="!saved" class="developer-form">
        <p class="form-error" role="alert">{{ error }}</p>
        <div><Button variant="secondary" @click="load">重试</Button></div>
      </div>
      <form v-else class="developer-form" :aria-busy="saving" novalidate @submit.prevent="save" @input="resetFeedback">
        <MallEndpointFields v-model="draft" :id="panelId" :url-label="'HTTPS ' + urlLabel"
          :saved="saved" :global-enabled="globalEnabled" :saving="saving" url-required />
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <p v-if="success" class="developer-feedback" role="status">{{ success }}</p>
        <div class="developer-actions">
          <Button type="submit" :disabled="globalEnabled === null || saving || !dirty">{{ saving ? '正在保存…' : '保存配置' }}</Button>
        </div>
      </form>
    </div>
  </section>
</template>
