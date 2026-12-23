<script setup lang="ts">
import { computed } from 'vue'
import type { MallEndpointConfig } from '../../api/developer-malls'
import { requiresEndpointCredential, type EndpointDraft } from './endpoint-configuration'

const props = defineProps<{
  id: string
  urlLabel: string
  serviceName?: string
  saved?: MallEndpointConfig
  globalEnabled: boolean | null
  urlRequired: boolean
  saving: boolean
}>()

const draft = defineModel<EndpointDraft>({ required: true })

const credentialRequired = computed(() => (props.urlRequired || Boolean(draft.value.url))
  && requiresEndpointCredential(draft.value, props.saved, props.globalEnabled === true))

const credentialHelp = computed(() => {
  if (credentialRequired.value) return '启用 Bearer 后，请填写此地址的服务凭证。'
  if (!props.saved?.credentialConfigured) return '可选填，开启 Bearer 时使用。'
  if (draft.value.url !== props.saved.url) return '更换地址时留空会清除旧凭证。'
  return '已配置凭证，留空可沿用。'
})

function changeBearer(event: Event) {
  draft.value.bearerEnabled = (event.target as HTMLInputElement).checked
}
</script>

<template>
  <div class="developer-endpoint-fields">
    <label class="field-label">{{ urlLabel }}
      <input
        v-model.trim="draft.url" class="field-input technical-id" type="url" :required="urlRequired"
        maxlength="1024" autocomplete="off" spellcheck="false" :disabled="saving"
      />
    </label>
    <label class="field-label developer-bearer-toggle">
      <input
        class="developer-bearer-switch" type="checkbox" role="switch"
        :checked="globalEnabled === true || draft.bearerEnabled"
        :disabled="saving || globalEnabled === null || globalEnabled"
        :aria-describedby="globalEnabled ? 'mall-bearer-policy-description' : undefined"
        @change="changeBearer"
      />
      {{ serviceName ? `发送 ${serviceName} 的 Bearer 凭证` : '发送 Bearer 凭证' }}
    </label>
    <label class="field-label">{{ serviceName ? serviceName + '服务凭证' : '服务凭证' }}
      <input
        v-model="draft.credential" class="field-input technical-id" type="password" :required="credentialRequired"
        minlength="32" maxlength="512" autocomplete="new-password" spellcheck="false"
        :disabled="saving" :aria-describedby="id + '-credential-help'"
      />
      <span :id="id + '-credential-help'" class="developer-row-meta developer-credential-help">{{ credentialHelp }}</span>
    </label>
  </div>
</template>
