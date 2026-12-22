<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, shallowRef } from 'vue'
import { ArrowLeft, ArrowRight, LoaderCircle, RefreshCw } from 'lucide-vue-next'
import {
  OpsApiError, opsApi, type EnforcementActivity, type EnforcementActivityType,
  type EnforcementFilters, type EnforcementPage, type EnforcementStatus,
} from '../api/ops'
import ConfigDialog from '../components/config/ConfigDialog.vue'
import { isUncertainWrite } from '../components/config/validation'
import Button from '../components/ui/Button.vue'
import { formatWorkflowTime } from '../components/workflows/workflowDisplay'

const typeLabels: Record<EnforcementActivityType, string> = { DAILY: '日常拼团', CAMPAIGN_SKU: '大促 SKU' }
const statusLabels: Record<EnforcementStatus, string> = {
  SCHEDULED: '待开场', ACTIVATING: '正在开场', ACTIVE: '在售', PROCESSING: '下架处理中', TAKEN_DOWN: '已下架',
}
const filters = reactive<EnforcementFilters>({ mallId: '', merchantId: '', keyword: '', type: '' })
let currentFilters: EnforcementFilters = { ...filters }
const result = shallowRef<EnforcementPage | null>(null)
const page = ref(1)
const loading = ref(true)
const listError = ref('')
const notice = ref('')
const heading = ref<HTMLHeadingElement | null>(null)
const selected = shallowRef<EnforcementActivity | null>(null)
const reason = ref('')
const processing = ref(false)
const error = ref('')
const reconcile = ref(false)
const canTakeDown = computed(() => selected.value && isEligible(selected.value))
let listRequest: AbortController | undefined
let trigger: HTMLElement | null = null

function isEligible(row: EnforcementActivity) {
  return row.status === 'SCHEDULED' || row.status === 'ACTIVATING' || row.status === 'ACTIVE'
}

function rowKey(row: EnforcementActivity) {
  return `${row.type}:${row.id}`
}

async function loadPage(next = page.value) {
  listRequest?.abort()
  const current = new AbortController()
  listRequest = current
  loading.value = true
  listError.value = ''
  try {
    const data = await opsApi.listEnforcementActivities(currentFilters, next, current.signal)
    if (!current.signal.aborted) {
      result.value = data
      page.value = next
    }
  } catch (failure) {
    if (current.signal.aborted) return
    if (failure instanceof OpsApiError && (failure.status === 401 || failure.status === 403)) result.value = null
    listError.value = failure instanceof OpsApiError ? failure.message : '无法加载活动，请重试。'
  } finally {
    if (listRequest === current) loading.value = false
  }
}

function search() {
  currentFilters = {
    mallId: filters.mallId.trim(), merchantId: filters.merchantId.trim(), type: filters.type, keyword: filters.keyword.trim(),
  }
  result.value = null
  page.value = 1
  notice.value = ''
  void loadPage()
}

function open(row: EnforcementActivity, event: MouseEvent) {
  trigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  selected.value = row
  reason.value = ''
  error.value = ''
  reconcile.value = false
  notice.value = ''
}

function close() {
  if (processing.value) return
  selected.value = null
  if (reconcile.value) void loadPage()
  const target = trigger
  trigger = null
  void nextTick(() => {
    if (target?.isConnected && !target.matches(':disabled')) target.focus()
    else heading.value?.focus()
  })
}

async function takeDown() {
  const row = selected.value
  const comment = reason.value.trim()
  if (!row || !isEligible(row) || !comment || comment.length > 500 || processing.value || reconcile.value) return
  processing.value = true
  error.value = ''
  try {
    const updated = await opsApi.takeDownActivity(row, comment)
    if (result.value) {
      result.value = { ...result.value, items: result.value.items.map(item => rowKey(item) === rowKey(updated) ? updated : item) }
    }
    notice.value = updated.status === 'TAKEN_DOWN'
      ? `已强制下架「${updated.name}」。`
      : `「${updated.name}」下架处理中，可刷新查看结果。`
    processing.value = false
    close()
  } catch (failure) {
    reconcile.value = isUncertainWrite(failure)
    error.value = reconcile.value
      ? '暂时无法确认下架结果，请关闭并刷新后核对状态。'
      : failure instanceof OpsApiError ? failure.message : '下架失败，请重试。'
  } finally {
    processing.value = false
  }
}

onMounted(() => void loadPage())
onUnmounted(() => listRequest?.abort())
</script>

<template>
  <section class="enforcement-view" aria-labelledby="enforcement-heading">
    <header class="enforcement-heading">
      <h1 id="enforcement-heading" ref="heading" tabindex="-1">活动监管</h1>
      <Button variant="secondary" :disabled="loading" @click="loadPage()">
        <RefreshCw :size="15" :class="{ spinner: loading }" aria-hidden="true" /> 刷新
      </Button>
    </header>

    <p v-if="notice" class="enforcement-notice" role="status">{{ notice }}</p>
    <div class="enforcement-panel" :aria-busy="loading">
      <form class="enforcement-filters" aria-label="查找活动" @submit.prevent="search">
        <label>
          <span class="field-label">商城编号</span>
          <input v-model="filters.mallId" class="field-input" maxlength="32" autocomplete="off" />
        </label>
        <label>
          <span class="field-label">店铺编号</span>
          <input v-model="filters.merchantId" class="field-input" maxlength="128" autocomplete="off" />
        </label>
        <label>
          <span class="field-label">活动类型</span>
          <select v-model="filters.type" class="field-input">
            <option value="">全部</option>
            <option v-for="(label, type) in typeLabels" :key="type" :value="type">{{ label }}</option>
          </select>
        </label>
        <label>
          <span class="field-label">活动或 SKU</span>
          <input id="activity-keyword" v-model="filters.keyword" class="field-input" maxlength="128" placeholder="名称或编号" autocomplete="off" />
        </label>
        <Button type="submit" :disabled="loading">查询</Button>
      </form>

      <div v-if="listError" class="enforcement-error form-error" role="alert">
        <span>{{ listError }}</span>
        <Button variant="secondary" :disabled="loading" @click="loadPage()">重试</Button>
      </div>
      <p v-if="!result && loading" class="enforcement-state" role="status">正在加载活动…</p>
      <template v-else-if="result">
        <table v-if="result.items.length" class="enforcement-table">
          <caption class="sr-only">活动监管列表</caption>
          <colgroup><col /><col class="scope-col" /><col class="status-col" /><col class="action-col" /></colgroup>
          <thead>
            <tr><th scope="col">活动</th><th scope="col">所属商城与店铺</th><th scope="col">状态</th><th scope="col">操作</th></tr>
          </thead>
          <tbody>
            <tr v-for="row in result.items" :key="rowKey(row)">
              <th scope="row">
                <span class="enforcement-name">{{ row.name }}</span>
                <span class="enforcement-meta">
                  {{ typeLabels[row.type] }} ·
                  <code class="technical-id">{{ row.type === 'CAMPAIGN_SKU' ? row.skuId : row.id }}</code>
                </span>
              </th>
              <td>
                <span class="enforcement-meta">商城 <code class="technical-id">{{ row.mallId }}</code></span>
                <span class="enforcement-meta">店铺 <code class="technical-id">{{ row.merchantId }}</code></span>
              </td>
              <td><span class="enforcement-status" :data-status="row.status">{{ statusLabels[row.status] }}</span></td>
              <td class="enforcement-action">
                <Button v-if="isEligible(row)" variant="secondary" :disabled="loading" @click="open(row, $event)">违规下架</Button>
                <Button v-else variant="secondary" :disabled="loading" @click="open(row, $event)">查看处置</Button>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-else class="enforcement-state">暂无符合条件的活动，试试调整查询条件。</p>
        <footer v-if="result.items.length || page > 1" class="enforcement-pagination">
          <span>第 {{ page }} 页 · 本页 {{ result.items.length }} 条</span>
          <nav v-if="result.hasMore || page > 1" aria-label="活动监管分页">
            <Button variant="secondary" :disabled="page === 1 || loading" @click="loadPage(page - 1)">
              <ArrowLeft :size="14" aria-hidden="true" /> 上一页
            </Button>
            <Button variant="secondary" :disabled="!result.hasMore || loading" @click="loadPage(page + 1)">
              下一页 <ArrowRight :size="14" aria-hidden="true" />
            </Button>
          </nav>
        </footer>
      </template>
    </div>

    <ConfigDialog
      v-if="selected"
      :title="canTakeDown ? '确认违规下架' : '处置详情'"
      :description="`${selected.name} · ${typeLabels[selected.type]}`"
      :busy="processing" @close="close"
    >
      <dl class="enforcement-detail">
        <dt>商城</dt><dd class="technical-id">{{ selected.mallId }}</dd>
        <dt>店铺</dt><dd class="technical-id">{{ selected.merchantId }}</dd>
        <template v-if="selected.campaignId">
          <dt>大促编号</dt><dd class="technical-id">{{ selected.campaignId }}</dd>
          <dt>SKU 编号</dt><dd class="technical-id">{{ selected.skuId }}</dd>
          <dt>报名编号</dt><dd class="technical-id">{{ selected.id }}</dd>
        </template>
        <template v-else>
          <dt>排期编号</dt><dd class="technical-id">{{ selected.id }}</dd>
        </template>
        <template v-if="selected.activityId">
          <dt>活动编号</dt><dd class="technical-id">{{ selected.activityId }}</dd>
        </template>
        <dt>当前状态</dt><dd>{{ statusLabels[selected.status] }}</dd>
        <template v-if="!canTakeDown">
          <template v-if="selected.reason"><dt>下架原因</dt><dd class="enforcement-reason">{{ selected.reason }}</dd></template>
          <template v-if="selected.operatorId"><dt>操作人编号</dt><dd class="technical-id">{{ selected.operatorId }}</dd></template>
          <template v-if="selected.requestedAt"><dt>提交时间</dt><dd>{{ formatWorkflowTime(selected.requestedAt) }}</dd></template>
          <template v-if="selected.completedAt"><dt>生效时间</dt><dd>{{ formatWorkflowTime(selected.completedAt) }}</dd></template>
        </template>
      </dl>
      <form v-if="canTakeDown" class="enforcement-form" :aria-busy="processing" @submit.prevent="takeDown">
        <p class="enforcement-impact">
          下架后将拦停开场或停止新开团和参团，且无法恢复。已锁单继续按原支付补报规则处理。
        </p>
        <div class="enforcement-field">
          <label class="field-label" for="enforcement-reason">下架原因</label>
          <textarea
            id="enforcement-reason" v-model="reason" class="field-input" rows="4"
            maxlength="500" required :disabled="processing || reconcile" aria-describedby="enforcement-reason-limit"
          ></textarea>
          <span id="enforcement-reason-limit" class="enforcement-meta">最多 500 字</span>
        </div>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <footer class="enforcement-dialog-actions">
          <Button v-if="reconcile" variant="secondary" @click="close">关闭并刷新</Button>
          <template v-else>
            <Button variant="secondary" :disabled="processing" @click="close">取消</Button>
            <Button type="submit" variant="danger" :disabled="!reason.trim() || processing">
              <LoaderCircle v-if="processing" :size="15" class="spinner" aria-hidden="true" />
              {{ processing ? '提交中…' : '确认下架' }}
            </Button>
          </template>
        </footer>
      </form>
      <footer v-else class="enforcement-dialog-actions">
        <Button variant="secondary" @click="close">完成</Button>
      </footer>
    </ConfigDialog>
  </section>
</template>

<style scoped>
.enforcement-view { max-width: 84rem; margin-inline: auto; padding: clamp(1.125rem, 3.3vw, 2.75rem); }
.enforcement-heading { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 1rem; margin-bottom: 1.5rem; }
.enforcement-heading h1 { margin: 0; font-size: 24px; font-weight: 680; letter-spacing: -.02em; line-height: 1.3; }
.enforcement-panel { min-width: 0; border: 1px solid var(--border); border-radius: .75rem; background: var(--sheet); }
.enforcement-filters { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)) auto; align-items: end; gap: .75rem; padding: .95rem; border-bottom: 1px solid var(--rule); }
.enforcement-filters label, .enforcement-field { display: grid; gap: .375rem; min-width: 0; }
.enforcement-notice { margin: 0 0 1rem; overflow-wrap: anywhere; }
.enforcement-error { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; margin: .95rem; }
.enforcement-state { display: grid; min-height: 10rem; align-content: center; margin: 0; padding: 1rem; text-align: center; color: var(--muted-foreground); }
.enforcement-table { width: 100%; table-layout: fixed; border-collapse: collapse; text-align: start; }
.scope-col { width: 25%; }
.status-col, .action-col { width: 8rem; }
.enforcement-table :is(th, td) { padding: .625rem .95rem; text-align: start; vertical-align: middle; overflow-wrap: anywhere; }
.enforcement-table thead th { color: var(--muted-foreground); font-size: .875rem; font-weight: 550; }
.enforcement-table tbody :is(th, td) { border-top: 1px solid var(--rule); }
.enforcement-table tbody tr:hover { background: var(--muted); }
.enforcement-name { display: block; font-weight: 600; }
.enforcement-meta { display: block; color: var(--muted-foreground); font-size: .875rem; font-weight: 400; }
.enforcement-status { font-size: .875rem; white-space: nowrap; color: var(--muted-foreground); }
.enforcement-status[data-status="ACTIVE"] { color: var(--positive); }
.enforcement-status[data-status="PROCESSING"], .enforcement-status[data-status="TAKEN_DOWN"] { color: var(--danger); }
.enforcement-table .enforcement-action, .enforcement-table thead th:last-child { text-align: end; }
.enforcement-pagination, .enforcement-pagination nav, .enforcement-dialog-actions { display: flex; flex-wrap: wrap; align-items: center; gap: .625rem; }
.enforcement-pagination { justify-content: space-between; border-top: 1px solid var(--rule); padding: .75rem .95rem; color: var(--muted-foreground); }
.enforcement-detail { display: grid; grid-template-columns: max-content minmax(0, 1fr); column-gap: .75rem; row-gap: .375rem; margin: 0 0 1rem; }
.enforcement-detail dt { color: var(--muted-foreground); }
.enforcement-detail dd { margin: 0; overflow-wrap: anywhere; }
.enforcement-reason { white-space: pre-wrap; }
.enforcement-form { display: grid; gap: .875rem; }
.enforcement-impact { margin: 0; color: var(--muted-foreground); line-height: 1.55; }
.enforcement-field textarea { resize: vertical; }
.enforcement-dialog-actions { justify-content: flex-end; }
@media (max-width: 900px) {
  .enforcement-filters { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .enforcement-filters .button { justify-self: start; }
}
@media (max-width: 650px) {
  .enforcement-table, .enforcement-table tbody { display: block; }
  .enforcement-table colgroup, .enforcement-table thead { display: none; }
  .enforcement-table tbody tr { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: .375rem .5rem; align-items: start; padding: .75rem .95rem; }
  .enforcement-table tbody tr + tr { border-top: 1px solid var(--rule); }
  .enforcement-table tbody :is(th, td) { border: 0; padding: 0; }
  .enforcement-table tbody th { grid-column: 1; grid-row: 1; }
  .enforcement-table tbody td:nth-child(2) { grid-column: 1; grid-row: 2; }
  .enforcement-table tbody td:nth-child(3) { grid-column: 2; grid-row: 1; text-align: end; }
  .enforcement-table tbody td:nth-child(4) { grid-column: 2; grid-row: 2; align-self: end; }
}
</style>
