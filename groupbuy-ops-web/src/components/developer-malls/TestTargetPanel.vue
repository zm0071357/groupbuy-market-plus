<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import Button from '../ui/Button.vue'
import ConfigDialog from '../config/ConfigDialog.vue'
import { toolsApi, type TestTarget } from '../../api/developer-tools'
import { validTarget } from './tools-model'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId:string }>()
const emit = defineEmits<{ forbidden:[] }>()
const open = ref(false)
const url = ref('')
const state = ref<TestTarget>()
const error = ref('')
const busy = ref(false)
const notice = ref('')
const removing = ref(false)
let request: AbortController | undefined
const route = useRoute()
onMounted(() => {
  if (route.hash==='#test-target') document.getElementById('test-target')?.scrollIntoView({ block:'center' })
})

async function run(save = false) {
  if (busy.value || (save && !removing.value && !validTarget(url.value))) return
  request?.abort()
  const active = request = new AbortController()
  error.value = notice.value = ''
  open.value = busy.value = true
  try {
    const data = save ? await toolsApi.save(props.mallId, removing.value ? '' : url.value, active.signal)
      : await toolsApi.target(props.mallId,active.signal)
    if (active.signal.aborted) return
    state.value = data
    url.value = data.testUrl ?? ''
    if (save) {
      notice.value = removing.value ? '已停用测试回调。' : '已登记测试地址，可在联调中心发送模拟通知。'
      open.value = false
    }
    removing.value = false
  } catch (e) {
    if (active.signal.aborted) return
    if ((e as { status?:number })?.status === 403) return emit('forbidden')
    error.value = developerMallError(e,'无法核对测试地址，请重新读取。')
    if (save) state.value = undefined
  } finally { if (!active.signal.aborted) busy.value = false }
}
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="developer-section" id="test-target">
    <div class="developer-section-heading">
      <div class="developer-section-copy">
        <h2>联调专用回调</h2>
        <p>仅接收模拟事件，不改变开团时绑定的正式地址。启用前请先在测试环境部署 SDK 的 trade-test 接口。</p>
        <p v-if="notice" role="status">{{ notice }}</p>
      </div>
      <Button variant="secondary" @click="run()">管理测试地址</Button>
    </div>
    <ConfigDialog v-if="open" :busy="busy" :title="removing ? '停用测试回调' : '联调专用回调'"
      description="请先向平台登记本商城的完整 HTTPS 测试地址。测试端点必须与真实订单处理隔离。" @close="open=false; removing=false">
      <form class="developer-dialog-form" @submit.prevent="run(true)">
        <template v-if="state">
          <p v-if="removing">确认清除当前测试地址吗？停用后将无法发送模拟通知。</p>
          <label v-else class="field-label">测试地址
            <input v-model.trim="url" class="field-input" type="url" autocomplete="off" :disabled="busy" maxlength="1024"
              required placeholder="https://test.example.com/groupbuy/trade/test-notify" />
            <span class="developer-row-meta">路径须以 /trade/test-notify 结尾，不可携带查询参数或片段。</span>
          </label>
          <p v-if="!removing && url && !validTarget(url)" role="alert" class="form-error">请输入有效的专用 HTTPS 测试地址。</p>
          <p v-if="state.testConfigured && !state.testApproved" class="form-error">当前地址已不在允许列表中，需重新获准。</p>
        </template>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <div class="developer-dialog-actions">
          <Button v-if="state?.testConfigured && !removing" variant="ghost" :disabled="busy" @click="removing=true">停用</Button>
          <Button variant="secondary" :disabled="busy" @click="open=false; removing=false">取消</Button>
          <Button v-if="state" type="submit" :variant="removing ? 'danger' : 'primary'" :disabled="busy || (!removing && !validTarget(url))">
            {{ removing ? '确认停用' : '保存地址' }}
          </Button>
          <Button v-else :disabled="busy" @click="run()">{{ busy ? '读取中…' : '重新读取' }}</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>
