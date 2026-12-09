<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { ApplicationInput } from '../../api/merchant'
import { validateCallback } from './onboarding'

const props = defineProps<{
  initial: ApplicationInput
  submitLabel: string
  busy: boolean
  callbackOnly?: boolean
  locked?: boolean
}>()
const emit = defineEmits<{ submit: [input: ApplicationInput] }>()
const { name, contactName, contactInfo, callbackUrl } = props.initial
const draft = reactive({ name, contactName, contactInfo, callbackUrl })
const callbackError = ref('')
const incomplete = computed(() => props.callbackOnly
  ? !draft.callbackUrl.trim()
  : Object.values(draft).some(value => !value.trim()))

function submit() {
  if (props.busy || incomplete.value) return
  const callbackUrl = draft.callbackUrl.trim()
  callbackError.value = validateCallback(callbackUrl)
  if (callbackError.value) {
    document.getElementById('application-callback')?.focus()
    return
  }
  emit('submit', {
    name: draft.name.trim(), contactName: draft.contactName.trim(), contactInfo: draft.contactInfo.trim(), callbackUrl,
  })
}
</script>

<template>
  <form class="application-form" @submit.prevent="submit">
    <fieldset class="fields form-grid" :disabled="busy">
      <div v-if="!callbackOnly" class="field full-width">
        <label for="application-name">商城名称</label>
        <input class="field-input" id="application-name" v-model="draft.name" name="name" maxlength="100" :readonly="locked" required />
      </div>
      <div v-if="!callbackOnly" class="field">
        <label for="application-contact-name">联系人</label>
        <input class="field-input" id="application-contact-name" v-model="draft.contactName" name="contactName" maxlength="100" autocomplete="name" :readonly="locked" required />
      </div>
      <div v-if="!callbackOnly" class="field">
        <label for="application-contact-info">联系方式</label>
        <input class="field-input"
          id="application-contact-info" v-model="draft.contactInfo" name="contactInfo" maxlength="200"
          placeholder="手机号码或电子邮箱" :readonly="locked" required
        />
      </div>
      <div class="field full-width">
        <label for="application-callback">HTTPS 回调地址</label>
        <input class="field-input"
          id="application-callback" v-model="draft.callbackUrl" name="callbackUrl" type="url"
          autocapitalize="none" spellcheck="false" maxlength="2048" placeholder="https://example.com/callback"
          aria-describedby="callback-hint" :aria-invalid="callbackError ? true : undefined"
          :readonly="locked" required @input="callbackError = ''"
        />
        <p v-if="callbackError" id="callback-hint" class="field-hint field-error" role="alert">{{ callbackError }}</p>
        <p v-else id="callback-hint" class="field-hint">
          {{ callbackOnly ? '地址变更后，平台会按新地址重新联调。' : '填写用于接收团一团通知的 HTTPS 地址。' }}
        </p>
      </div>
    </fieldset>
    <div class="actions">
      <button type="submit" class="button button-primary" :disabled="busy || incomplete">
        {{ busy ? '提交中…' : submitLabel }}
      </button>
      <slot />
    </div>
  </form>
</template>
