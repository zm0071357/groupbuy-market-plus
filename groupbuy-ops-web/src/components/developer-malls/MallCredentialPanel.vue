<script setup lang="ts">
import { KeyRound } from 'lucide-vue-next'
import { nextTick, ref } from 'vue'
import { developerMallsApi } from '../../api/developer-malls'
import ConfigDialog from '../config/ConfigDialog.vue'
import Button from '../ui/Button.vue'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId: string }>()
const visible = ref(false)
const busy = ref(false)
const credential = ref('')
const error = ref('')
const copied = ref(false)
const trigger = ref<HTMLElement | null>(null)

function open(event: MouseEvent) {
  trigger.value = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  error.value = ''
  copied.value = false
  visible.value = true
}

function close() {
  if (busy.value) return
  credential.value = ''
  visible.value = false
  void nextTick(() => trigger.value?.focus())
}

async function issue() {
  if (busy.value || credential.value) return
  busy.value = true
  error.value = ''
  try {
    credential.value = (await developerMallsApi.issueCredential(props.mallId)).token
  } catch (failure) {
    error.value = developerMallError(failure, '无法确认密钥签发结果。请核对商城接入情况后再试。')
  } finally {
    busy.value = false
  }
}

async function copy() {
  if (!credential.value) return
  try {
    await navigator.clipboard.writeText(credential.value)
    copied.value = true
    error.value = ''
  } catch {
    error.value = '无法访问剪贴板，请手动复制密钥。'
  }
}
</script>

<template>
  <section class="developer-credential" aria-labelledby="mall-credential-title">
    <div class="developer-section-heading">
      <div class="developer-section-copy">
        <h2 id="mall-credential-title">接口密钥</h2>
        <p>使用商城编号和密钥调用拼团接口。开团锁单时传入整团结果回调地址。</p>
      </div>
      <Button @click="open"><KeyRound :size="16" aria-hidden="true" /> 签发接口密钥</Button>
    </div>
  </section>
  <ConfigDialog v-if="visible" :title="credential ? '保存接口密钥' : '签发接口密钥'"
    :description="credential ? '密钥仅在本次显示，请保存到商城的安全配置中。' : '签发后，如果商城已有接口密钥，旧密钥立即失效。已接入商城应及时更新调用方配置。'"
    :busy="busy" @close="close">
    <form class="developer-dialog-form" @submit.prevent="issue">
      <label v-if="credential" class="field-label">新密钥
        <input class="field-input technical-id" :value="credential" readonly autocomplete="off" spellcheck="false" />
      </label>
      <p v-if="copied" class="developer-feedback" role="status">密钥已复制。</p>
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
      <div class="developer-dialog-actions">
        <template v-if="credential">
          <Button variant="secondary" @click="close">完成</Button>
          <Button @click="copy">复制密钥</Button>
        </template>
        <template v-else>
          <Button variant="secondary" :disabled="busy" @click="close">取消</Button>
          <Button type="submit" :disabled="busy">{{ busy ? '正在签发…' : '确认签发' }}</Button>
        </template>
      </div>
    </form>
  </ConfigDialog>
</template>
