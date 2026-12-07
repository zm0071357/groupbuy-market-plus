<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { Plus, RefreshCw } from 'lucide-vue-next'
import { opsApi, WORKFLOW_PERMISSIONS, type Campaign, type CampaignDraft, type MallConfig } from '../api/ops'
import { useSessionStore } from '../stores/session'
import Button from '../components/ui/Button.vue'
import ConfigDialog from '../components/config/ConfigDialog.vue'
import WorkflowList from '../components/workflows/WorkflowList.vue'
import { useWorkflowList, workflowError } from '../components/workflows/useWorkflowList'
import { campaignLabels, formatWorkflowTime } from '../components/workflows/workflowDisplay'
import '../components/workflows/workflows.css'

const session = useSessionStore()
const canWrite = computed(() => session.hasPermission(WORKFLOW_PERMISSIONS.writeCampaigns))
const canReview = computed(() => session.hasPermission(WORKFLOW_PERMISSIONS.reviewSubmissions))
const { rows, cursors, loading, hasNext, error, load, previous, next } = useWorkflowList(opsApi.listCampaigns)
const detail = ref<Campaign | null>(null)
const detailLoading = ref(false)
const detailError = ref('')
const detailHeading = ref<HTMLHeadingElement | null>(null)
const formHeading = ref<HTMLHeadingElement | null>(null)
const editing = ref<CampaignDraft | null>(null)
const editId = ref<number>()
const malls = ref<MallConfig[]>([])
const mallLoading = ref(false)
const mallCursor = ref<string>()
const mallError = ref('')
const action = ref<'publish' | 'end' | null>(null)
const busy = ref(false)
const failure = ref('')
const success = ref('')
let detailRequest: AbortController | undefined
let mallRequest: AbortController | undefined
let trigger: HTMLElement | null = null

function shanghaiTime(instant: string) {
  const time = new Date(instant).valueOf()
  return Number.isNaN(time) ? '' : new Date(time + 8 * 60 * 60 * 1000).toISOString().slice(0, 19)
}

function toInstant(local: string) {
  return `${local.length === 16 ? local + ':00' : local}+08:00`
}

async function loadMalls(afterMallId = '') {
  mallRequest?.abort()
  const current = new AbortController()
  mallRequest = current
  mallError.value = ''
  mallLoading.value = true
  try {
    const result = await opsApi.listMalls(afterMallId, 100, current.signal)
    if (current.signal.aborted) return
    const enabled = result.filter(mall => mall.enabled)
    malls.value = afterMallId ? [...malls.value, ...enabled] : enabled
    mallCursor.value = result.length === 100 ? result.at(-1)?.mallId : undefined
  } catch (problem) {
    if (!current.signal.aborted) mallError.value = workflowError(problem, '商城列表加载失败，请重试。')
  } finally {
    if (mallRequest === current) mallLoading.value = false
  }
}

async function showDetail(id: number, event?: MouseEvent) {
  if (event) trigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  detailRequest?.abort()
  const current = new AbortController()
  detailRequest = current
  detailLoading.value = true
  detailError.value = ''
  detail.value = null
  editing.value = null
  try {
    const result = await opsApi.getCampaign(id, current.signal)
    if (current.signal.aborted) return
    detail.value = result
    await nextTick(() => detailHeading.value?.focus())
  } catch (problem) {
    if (!current.signal.aborted) detailError.value = workflowError(problem, '大促详情加载失败，请重试。')
  } finally {
    if (detailRequest === current) detailLoading.value = false
  }
}

function closeDetail() {
  detailRequest?.abort()
  detail.value = null
  detailError.value = ''
  detailLoading.value = false
  trigger?.focus()
}

function startDraft(campaign: Campaign | null, event?: MouseEvent) {
  if (event) trigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  failure.value = ''
  success.value = ''
  if (!campaign) closeDetail()
  editId.value = campaign?.id
  editing.value = {
    name: campaign?.name ?? '',
    mallIds: [...(campaign?.mallIds ?? [])],
    registrationStart: shanghaiTime(campaign?.registrationStart ?? ''),
    registrationEnd: shanghaiTime(campaign?.registrationEnd ?? ''),
    startTime: shanghaiTime(campaign?.startTime ?? ''),
    endTime: shanghaiTime(campaign?.endTime ?? ''),
    targetCount: campaign?.targetCount ?? 2,
    validMinutes: campaign?.validMinutes ?? 60,
    rules: campaign?.rules ?? '',
  }
  void loadMalls()
  void nextTick(() => formHeading.value?.focus())
}

function closeDraft() {
  mallRequest?.abort()
  editing.value = null
  failure.value = ''
  void nextTick(() => {
    if (detail.value) detailHeading.value?.focus()
    else trigger?.focus()
  })
}

async function save() {
  const draft = editing.value
  if (!draft || busy.value) return
  const submission: CampaignDraft = {
    ...draft, name: draft.name.trim(), rules: draft.rules.trim(),
    registrationStart: toInstant(draft.registrationStart), registrationEnd: toInstant(draft.registrationEnd),
    startTime: toInstant(draft.startTime), endTime: toInstant(draft.endTime),
  }
  if (!submission.name || submission.mallIds.length === 0) {
    failure.value = '请填写活动名称并选择至少一家开放商城。'
    return
  }
  if (submission.mallIds.length > 100) {
    failure.value = '每场大促最多开放 100 家商城。'
    return
  }
  const registrationStart = Date.parse(submission.registrationStart)
  const registrationEnd = Date.parse(submission.registrationEnd)
  const start = Date.parse(submission.startTime)
  const end = Date.parse(submission.endTime)
  if (!(registrationStart < registrationEnd && registrationEnd <= start && start < end)) {
    failure.value = '请按报名开始、报名结束、活动开始、活动结束的顺序填写时间。'
    return
  }
  busy.value = true
  failure.value = ''
  try {
    const result = await opsApi.saveCampaign(submission, editId.value)
    editing.value = null
    success.value = '大促草稿已保存。'
    await showDetail(result.id)
    void load()
  } catch (problem) {
    failure.value = workflowError(problem, '保存大促失败，请重试。')
  } finally {
    busy.value = false
  }
}

function confirm(kind: 'publish' | 'end') {
  action.value = kind
  failure.value = ''
  success.value = ''
}

function closeAction() {
  action.value = null
  failure.value = ''
  void nextTick(() => detailHeading.value?.focus())
}

async function changeStatus() {
  if (!detail.value || !action.value || busy.value) return
  const id = detail.value.id
  const kind = action.value
  busy.value = true
  failure.value = ''
  try {
    await opsApi.setCampaignStatus(id, kind)
    success.value = kind === 'publish' ? '大促已发布。' : '已提交结束操作，活动商品将陆续停止新开团。'
    action.value = null
    await showDetail(id)
    void load()
  } catch (problem) {
    failure.value = workflowError(problem, '操作失败，请核对大促状态后重试。')
  } finally {
    busy.value = false
  }
}

onMounted(() => void load())
onUnmounted(() => { detailRequest?.abort(); mallRequest?.abort() })
</script>

<template>
  <section class="workflow-view" aria-labelledby="campaigns-title">
    <header class="workflow-heading">
      <h1 id="campaigns-title">平台大促</h1>
      <div class="workflow-actions">
        <Button variant="secondary" :disabled="loading || busy" @click="load()">
          <RefreshCw :size="15" aria-hidden="true" /> 刷新
        </Button>
        <Button v-if="canWrite" :disabled="busy || !!editing" @click="startDraft(null, $event)">
          <Plus :size="16" aria-hidden="true" /> 新建大促
        </Button>
      </div>
    </header>
    <p v-if="success" class="workflow-success" role="status">{{ success }}</p>
    <section v-if="editing" class="workflow-panel workflow-panel-body" aria-labelledby="campaign-form-title">
      <h2 id="campaign-form-title" ref="formHeading" tabindex="-1">{{ editId ? '编辑草稿' : '新建大促' }}</h2>
      <form class="workflow-form" @submit.prevent="save">
        <label class="field-label">活动名称<input v-model="editing.name" class="field-input" maxlength="64" required :disabled="busy" /></label>
        <fieldset class="mall-selection" :disabled="busy">
          <legend class="field-label">开放商城</legend>
          <p v-if="mallError" class="form-error" role="alert">{{ mallError }}</p>
          <p v-if="!malls.length && !mallLoading && !mallError">暂无可选的已开通商城</p>
          <div class="mall-options">
            <label v-for="mall in malls" :key="mall.mallId">
              <input v-model="editing.mallIds" type="checkbox" :value="mall.mallId" :disabled="editing.mallIds.length >= 100 && !editing.mallIds.includes(mall.mallId)" />
              <span>{{ mall.name }} <small class="technical-id">{{ mall.mallId }}</small></span>
            </label>
          </div>
          <p v-if="editing.mallIds.length" class="selected-malls">已选择 {{ editing.mallIds.length }} 家商城（最多 100 家） · {{ editing.mallIds.join('、') }}</p>
          <p v-if="mallLoading" role="status">正在加载商城</p>
          <Button v-else-if="mallError || mallCursor" variant="secondary" @click="loadMalls(mallCursor)">
            {{ mallError ? '重试' : '加载更多商城' }}
          </Button>
        </fieldset>
        <p class="time-hint">以下时间均使用北京时间（UTC+8）</p>
        <div class="workflow-form-grid">
          <label class="field-label">报名开始<input v-model="editing.registrationStart" class="field-input" type="datetime-local" step="1" required :disabled="busy" /></label>
          <label class="field-label">报名结束<input v-model="editing.registrationEnd" class="field-input" type="datetime-local" step="1" required :disabled="busy" /></label>
          <label class="field-label">活动开始<input v-model="editing.startTime" class="field-input" type="datetime-local" step="1" required :disabled="busy" /></label>
          <label class="field-label">活动结束<input v-model="editing.endTime" class="field-input" type="datetime-local" step="1" required :disabled="busy" /></label>
          <label class="field-label">成团人数<input v-model.number="editing.targetCount" class="field-input" type="number" min="2" max="10000" required :disabled="busy" /></label>
          <label class="field-label">单团有效期（分钟）<input v-model.number="editing.validMinutes" class="field-input" type="number" min="1" max="10080" required :disabled="busy" /></label>
        </div>
        <label class="field-label">规则说明<textarea v-model="editing.rules" class="field-input" maxlength="2000" rows="4" :disabled="busy" /></label>
        <p v-if="failure" class="form-error" role="alert">{{ failure }}</p>
        <div class="workflow-actions">
          <Button type="submit" :disabled="busy">{{ busy ? '正在保存' : '保存草稿' }}</Button>
          <Button variant="secondary" :disabled="busy" @click="closeDraft">取消</Button>
        </div>
      </form>
    </section>
    <WorkflowList
      :loading="loading" :error="error" :count="rows.length" :page="cursors.length"
      :has-next="hasNext" empty="暂无平台大促"
      @retry="load()" @previous="previous" @next="next"
    >
      <table class="workflow-table">
        <caption class="sr-only">平台大促列表</caption>
        <thead><tr><th scope="col">活动名称</th><th scope="col">状态</th><th scope="col" class="workflow-mobile-secondary">活动时间（北京时间）</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <th scope="row"><span class="workflow-identity">{{ row.name }}<small class="technical-id">{{ row.id }}</small></span></th>
            <td><span class="workflow-status" :data-state="row.status">{{ campaignLabels[row.status] }}</span></td>
            <td class="workflow-mobile-secondary"><time :datetime="row.startTime">{{ formatWorkflowTime(row.startTime) }}</time><small><time :datetime="row.endTime">至 {{ formatWorkflowTime(row.endTime) }}</time></small></td>
            <td class="workflow-row-action"><Button variant="secondary" :disabled="busy || !!editing" @click="showDetail(row.id, $event)">查看详情</Button></td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>
    <section v-if="!editing && (detailLoading || detailError || detail)" class="workflow-panel workflow-panel-body" aria-labelledby="campaign-detail-title" :aria-busy="detailLoading">
      <div class="workflow-heading">
        <h2 id="campaign-detail-title" ref="detailHeading" tabindex="-1">大促详情</h2>
        <Button variant="secondary" :disabled="busy" @click="closeDetail">关闭详情</Button>
      </div>
      <p v-if="detailLoading" role="status">正在加载大促详情</p>
      <p v-else-if="detailError" class="form-error" role="alert">{{ detailError }}</p>
      <template v-else-if="detail">
        <dl class="workflow-detail">
          <div><dt>活动名称</dt><dd>{{ detail.name }}</dd></div>
          <div><dt>活动状态</dt><dd>{{ campaignLabels[detail.status] }}</dd></div>
          <div><dt>报名期（北京时间）</dt><dd>{{ formatWorkflowTime(detail.registrationStart) }} 至 {{ formatWorkflowTime(detail.registrationEnd) }}</dd></div>
          <div><dt>活动期（北京时间）</dt><dd>{{ formatWorkflowTime(detail.startTime) }} 至 {{ formatWorkflowTime(detail.endTime) }}</dd></div>
          <div><dt>成团人数</dt><dd>{{ detail.targetCount }} 人</dd></div>
          <div><dt>单团有效期</dt><dd>{{ detail.validMinutes }} 分钟</dd></div>
          <div><dt>开放商城</dt><dd>{{ detail.mallIds.join('、') }}</dd></div>
          <div><dt>规则说明</dt><dd>{{ detail.rules || '—' }}</dd></div>
        </dl>
        <div class="workflow-actions">
          <template v-if="canWrite && detail.status === 'DRAFT'">
            <Button @click="confirm('publish')">发布大促</Button>
            <Button variant="secondary" @click="startDraft(detail)">编辑草稿</Button>
          </template>
          <Button v-else-if="canWrite && detail.status === 'PUBLISHED'" variant="secondary" @click="confirm('end')">结束大促</Button>
          <RouterLink v-if="canReview && detail.status !== 'DRAFT'" class="workflow-list-link" :to="{ name: 'submissions', query: { campaignId: detail.id } }">
            查看商品报名
          </RouterLink>
        </div>
      </template>
    </section>
    <ConfigDialog
      v-if="action" :title="action === 'publish' ? '发布大促' : '结束大促'"
      :description="action === 'publish' ? '发布后，活动时间和拼团规则将锁定。' : '提交后停止报名，商品下架后停止新开团，已有订单按原流程处理。'"
      :busy="busy" @close="closeAction"
    >
      <form class="workflow-form" @submit.prevent="changeStatus">
        <p v-if="failure" class="form-error" role="alert">{{ failure }}</p>
        <div class="workflow-actions">
          <Button type="submit" :variant="action === 'end' ? 'danger' : 'primary'" :disabled="busy">{{ busy ? '正在提交' : '确认' }}</Button>
          <Button variant="secondary" :disabled="busy" @click="closeAction">取消</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>

<style scoped>
.mall-selection { min-width: 0; border: 1px solid var(--border); border-radius: var(--radius); padding: .75rem; }
.mall-selection legend { padding-inline: .25rem; }
.mall-options { display: flex; flex-wrap: wrap; gap: .5rem 1rem; }
.mall-options label { display: inline-flex; align-items: baseline; gap: .375rem; overflow-wrap: anywhere; }
.mall-options input { accent-color: var(--primary); }
.mall-options small, .selected-malls, .time-hint { color: var(--muted-foreground); }
.time-hint { margin: 0; }
</style>
