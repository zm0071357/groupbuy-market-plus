<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import type { ApplicationInput } from '../../api/merchant'

const props = defineProps<{
  initial: ApplicationInput
  submitLabel: string
  busy: boolean
  locked?: boolean
}>()
const emit = defineEmits<{ submit: [input: ApplicationInput] }>()
const draft = reactive({ ...props.initial })
const websiteError = ref('')
const websiteInput = ref<HTMLInputElement | null>(null)
const incomplete = computed(() => Object.values(draft).some(value => !value.trim()))

function submit() {
  if (props.busy || incomplete.value) return
  const website = draft.website.trim()
  try {
    const url = new URL(website)
    if (!/^https?:\/\//i.test(website) || !url.hostname || url.username || url.password || url.port === '0') {
      throw new Error()
    }
  } catch {
    websiteError.value = '请填写有效的 HTTP 或 HTTPS 商城站点地址。'
    websiteInput.value?.focus()
    return
  }
  emit('submit', {
    name: draft.name.trim(),
    legalEntity: draft.legalEntity.trim(),
    website,
    contactName: draft.contactName.trim(),
    contactInfo: draft.contactInfo.trim(),
  })
}
</script>

<template>
  <form class="workflow-form" @submit.prevent="submit">
    <fieldset class="workflow-form-grid onboarding-fields" :disabled="busy">
      <div class="onboarding-field">
        <label for="application-name">商城名称</label>
        <input id="application-name" v-model="draft.name" class="field-input" name="name" maxlength="100" :readonly="locked" required />
      </div>
      <div class="onboarding-field">
        <label for="application-entity">商城主体</label>
        <input id="application-entity" v-model="draft.legalEntity" class="field-input" name="legalEntity" autocomplete="organization" maxlength="200" :readonly="locked" required />
      </div>
      <div class="onboarding-field onboarding-full-row">
        <label for="application-website">商城站点</label>
        <input id="application-website" ref="websiteInput" v-model="draft.website" class="field-input" name="website" type="url" autocomplete="url" maxlength="2048"
          placeholder="https://" :readonly="locked" :aria-invalid="websiteError ? 'true' : undefined"
          :aria-describedby="websiteError ? 'website-error' : undefined" required @input="websiteError = ''" />
        <p v-if="websiteError" id="website-error" class="field-hint field-error" role="alert">{{ websiteError }}</p>
      </div>
      <div class="onboarding-field">
        <label for="application-contact-name">联系人</label>
        <input id="application-contact-name" v-model="draft.contactName" class="field-input" name="contactName" maxlength="100" autocomplete="name" :readonly="locked" required />
      </div>
      <div class="onboarding-field">
        <label for="application-contact-info">联系方式</label>
        <input id="application-contact-info" v-model="draft.contactInfo" class="field-input" name="contactInfo" maxlength="200"
          placeholder="手机号码或电子邮箱" :readonly="locked" required />
      </div>
    </fieldset>
    <div class="workflow-actions onboarding-detail-actions">
      <slot />
      <button type="submit" class="button button-primary" :disabled="busy || incomplete">{{ busy ? '提交中…' : submitLabel }}</button>
    </div>
  </form>
</template>
