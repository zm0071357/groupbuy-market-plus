<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { LoaderCircle } from 'lucide-vue-next'
import { GAMEPLAY_LABELS, OpsApiError, opsApi, type Gameplay, type MallConfig, type MallGameplayChange } from '../../api/ops'
import Button from '../ui/Button.vue'
import { formatWorkflowTime } from '../workflows/workflowDisplay'
import ConfigDialog from './ConfigDialog.vue'
import { isUncertainWrite } from './validation'

const props = defineProps<{ mall: MallConfig }>()
const emit = defineEmits<{ close: []; saved: [message: string] }>()
const types = Object.keys(GAMEPLAY_LABELS) as Gameplay[]
const original = ref<Gameplay[] | null>(null)
const selected = ref<Gameplay[]>([])
const latestChange = ref<MallGameplayChange | null>(null)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const reconcile = ref(false)
let request: AbortController | undefined

const changed = computed(() => original.value !== null && types.some(type =>
  selected.value.includes(type) !== original.value?.includes(type)))

async function load() {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const { allowedPlayTypes, latestChange: change } = await opsApi.getMallGameplay(props.mall.mallId, current.signal)
    if (current.signal.aborted) return
    original.value = allowedPlayTypes
    selected.value = [...allowedPlayTypes]
    latestChange.value = change ?? null
    reconcile.value = false
  } catch (failure) {
    if (!current.signal.aborted) error.value = failure instanceof OpsApiError ? failure.message : '无法加载玩法授权，请重试。'
  } finally {
    if (request === current) loading.value = false
  }
}

async function save() {
  if (loading.value || saving.value || !changed.value || reconcile.value) return
  error.value = ''
  saving.value = true
  try {
    await opsApi.updateMallGameplay(props.mall.mallId, types.filter(type => selected.value.includes(type)))
    emit('saved', `已保存玩法授权 · ${props.mall.name}`)
    emit('close')
  } catch (failure) {
    reconcile.value = isUncertainWrite(failure)
    error.value = reconcile.value
      ? '暂时无法确认保存结果，请重新加载授权后核对。'
      : failure instanceof OpsApiError ? failure.message : '保存玩法授权失败，请重试。'
  } finally {
    saving.value = false
  }
}

onMounted(load)
onUnmounted(() => request?.abort())
</script>

<template>
  <ConfigDialog
    title="玩法授权" :description="`${mall.name} · ${mall.mallId}`"
    :busy="saving" @close="emit('close')"
  >
    <form class="gameplay-form" :aria-busy="loading || saving" @submit.prevent="save">
      <p v-if="loading" class="gameplay-note" role="status">正在加载玩法授权…</p>
      <fieldset v-else-if="original" class="gameplay-options" :disabled="saving || reconcile">
        <legend class="field-label">商城可用玩法</legend>
        <label v-for="type in types" :key="type">
          <input v-model="selected" type="checkbox" :value="type" />
          {{ GAMEPLAY_LABELS[type] }}
        </label>
      </fieldset>
      <p v-if="original && !loading" class="gameplay-note">收回后限制新建、发布及大促 SKU 获批。已发布排期和已获批方案继续执行。</p>
      <p v-if="original && selected.length === 0 && !loading" class="gameplay-note" role="status">
        保存后，该商城的全部玩法均受限。
      </p>
      <div v-if="latestChange && !loading" class="gameplay-audit">
        <p>最近一次调整</p>
        <p class="gameplay-note">{{ latestChange.description }}</p>
        <p class="gameplay-note">运营账号 {{ latestChange.actorId }} · {{ formatWorkflowTime(latestChange.changedAt) }}</p>
      </div>
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
      <footer class="gameplay-actions">
        <Button variant="secondary" :disabled="saving" @click="emit('close')">取消</Button>
        <Button v-if="reconcile || (!original && !loading)" @click="load">重新加载</Button>
        <Button v-else type="submit" :disabled="!changed || loading || saving">
          <LoaderCircle v-if="saving" :size="15" class="spinner" aria-hidden="true" />
          {{ saving ? '保存中…' : '保存授权' }}
        </Button>
      </footer>
    </form>
  </ConfigDialog>
</template>

<style scoped>
.gameplay-form { display: grid; gap: .875rem; }
.gameplay-options { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .25rem .75rem; min-width: 0; }
.gameplay-options legend { margin-bottom: .5rem; }
.gameplay-options label { display: flex; min-height: 2.5rem; align-items: center; gap: .625rem; }
.gameplay-options input { width: 1rem; height: 1rem; flex: 0 0 1rem; }
.gameplay-note { margin: 0; color: var(--muted-foreground); line-height: 1.55; }
.gameplay-audit { border-top: 1px solid var(--border); padding-top: .75rem; overflow-wrap: anywhere; }
.gameplay-audit p { margin: 0; }
.gameplay-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: .625rem; }
</style>
