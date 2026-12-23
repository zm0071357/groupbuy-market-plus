<script setup lang="ts">
import { computed, defineAsyncComponent, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { Plus, RefreshCw } from 'lucide-vue-next'
import { audienceTagsApi, type LoadAudienceTags } from '../../api/audience-tags'
import { campaignApi, PLAY_LABELS, type Campaign, type CampaignSaveInput, type CampaignGrant, type CampaignOptions, type Submission } from '../../api/campaign'
import { errorMessage } from '../../api/merchant'
import { useSessionStore } from '../../stores/session'
import Button from '../../components/ui/Button.vue'
import ConfigDialog from '../../components/config/ConfigDialog.vue'
import WorkflowList from '../../components/workflows/WorkflowList.vue'
import { formatWorkflowTime } from '../../components/workflows/workflowDisplay'
import CampaignDraftForm from '../../components/campaigns/CampaignDraftForm.vue'
import CampaignTerms from '../../components/campaigns/CampaignTerms.vue'
import SubmissionTerms from '../../components/campaigns/SubmissionTerms.vue'
import { phase, submissionStatus } from '../../components/campaigns/campaignDisplay'
import { useCampaignList } from '../../components/campaigns/useCampaignList'
import '../../components/workflows/workflows.css'
import '../../components/campaigns/campaigns.css'

const MallCampaignEnrollmentReview = defineAsyncComponent(() => import('../../components/campaign-enrollment/MallCampaignEnrollmentReview.vue'))
const session = useSessionStore()
const accessLoading = ref(true)
const accessError = ref('')
const mallId = ref('')
const loadAudienceTags: LoadAudienceTags = (keyword, cursor, signal) =>
  audienceTagsApi.forCampaign(mallId.value, keyword, cursor, signal)
const access = computed(() => session.campaignAccess.find(item => item.mallId === mallId.value))
const list = useCampaignList((after, limit, signal) => campaignApi.listMall(mallId.value, after, limit, signal))
const { rows, cursors, loading, error, hasNext } = list

const selected = ref<Campaign | null>(null)
const submissions = useCampaignList((after, limit, signal) =>
  campaignApi.listMallSubmissions(mallId.value, selected.value!.id, after, limit, signal))
const { rows: submitted, cursors: submittedCursors, loading: submittedLoading,
  error: submittedError, hasNext: submittedHasNext } = submissions
const submission = ref<Submission | null>(null)
const editor = ref<{ campaign: Campaign | null } | null>(null)
const editorOptions = ref<CampaignOptions | null>(null)
const editorOptionsError = ref('')
let editorOptionsRequest: AbortController | undefined
const busy = ref(false)
const issue = ref('')
const notice = ref('')
const details = ref<HTMLHeadingElement | null>(null)
const submissionHeading = ref<HTMLHeadingElement | null>(null)
const formHeading = ref<HTMLHeadingElement | null>(null)
const now = ref(Date.now())
const clock = window.setInterval(() => { now.value = Date.now() }, 1000)
let focusReturn: HTMLElement | null = null

type Action = 'publish' | 'end' | 'approve' | 'reject' | 'offline'
const action = ref<Action | null>(null)
const reason = ref('')
const actionLabels: Record<Action, { title: string; explanation: string }> = {
  publish: { title: '发布大促', explanation: '发布后，活动排期、团规则和可选优惠将锁定。' },
  end: { title: '提前结束', explanation: '本场商品停止开团和参团，已支付旧单可在补报窗口内继续处理。' },
  approve: { title: '通过商品报名', explanation: '整份商品方案同时通过，开场时仍会复核商品和各档优惠。' },
  reject: { title: '驳回商品报名', explanation: '驳回原因将显示给店铺。若只有某一档有问题，请注明该档位。' },
  offline: { title: '强制下架商品', explanation: '该商品退出本场且不可恢复，同场其他商品继续。' },
}

const canReviewSubmission = computed(() => access.value?.canReview && submission.value?.status === 'PENDING'
  && selected.value?.status === 'PUBLISHED' && now.value < Date.parse(selected.value.startAt))
const canOfflineSubmission = computed(() => access.value?.canPublish && submission.value
  && selected.value?.status === 'PUBLISHED' && now.value >= Date.parse(selected.value.startAt)
  && now.value < Date.parse(selected.value.endAt)
  && (submission.value.status === 'ACTIVE' || submission.value.status === 'APPROVED' || submission.value.offlinePending))

const showingGrants = ref(false)
const grants = ref<CampaignGrant[]>([])
const grant = ref<CampaignGrant>({ accountId: '', canPublish: false, canReview: false })
const grantsLoading = ref(false)
const grantCursors = ref(['0'])
const grantHasNext = ref(false)
const grantsError = ref('')
let grantsRequest: AbortController | undefined

async function loadAccess() {
  accessLoading.value = true
  accessError.value = ''
  try {
    const result = await session.refreshCampaignAccess()
    if (!result.some(item => item.mallId === mallId.value)) mallId.value = result[0]?.mallId ?? ''
  } catch (failure) {
    accessError.value = errorMessage(failure, '商城权限加载失败，请重试。')
  } finally {
    accessLoading.value = false
  }
}

watch(mallId, () => {
  list.clear()
  selectCampaign(null)
  grantsRequest?.abort()
  showingGrants.value = false
  grantCursors.value = ['0']
  grants.value = []
  editor.value = null
  notice.value = ''
  issue.value = ''
  if (mallId.value) void list.load()
})

function selectCampaign(campaign: Campaign | null, focus = false) {
  editor.value = null
  submission.value = null
  submissions.clear()
  selected.value = campaign
  if (campaign && access.value) void submissions.load()
  if (campaign && focus) void nextTick(() => details.value?.focus())
}

function selectSubmission(product: Submission) {
  submission.value = product
  void nextTick(() => submissionHeading.value?.focus())
}

watch(editor, current => {
  editorOptionsRequest?.abort()
  editorOptions.value = null
  editorOptionsError.value = ''
  if (current && current.campaign?.status !== 'PUBLISHED') void loadEditorOptions()
})

async function loadEditorOptions() {
  editorOptionsRequest?.abort()
  const request = new AbortController()
  editorOptionsRequest = request
  const current = editor.value
  editorOptionsError.value = ''
  try {
    const options = await campaignApi.options(mallId.value, request.signal)
    if (!request.signal.aborted && editor.value === current) editorOptions.value = options
  } catch (failure) {
    if (!request.signal.aborted && editor.value === current) {
      editorOptionsError.value = errorMessage(failure, '商城可用玩法和优惠方式加载失败，请重试。')
    }
  }
}

function edit(campaign: Campaign | null) {
  focusReturn = document.activeElement instanceof HTMLElement ? document.activeElement : null
  editor.value = { campaign }
  issue.value = ''
  void nextTick(() => formHeading.value?.focus())
}

function closeEditor() {
  editor.value = null
  issue.value = ''
  void nextTick(() => focusReturn?.focus())
}

async function save(draft: CampaignSaveInput) {
  if (busy.value || !editor.value || !access.value?.canPublish) return
  busy.value = true
  issue.value = ''
  try {
    const result = await campaignApi.save(mallId.value, draft, editor.value.campaign?.id)
    selectCampaign(result, true)
    notice.value = result.status === 'DRAFT' ? '大促草稿已保存。' : '展示内容已更新。'
    await list.load()
  } catch (failure) {
    issue.value = errorMessage(failure, '活动保存失败，请重试。')
  } finally {
    busy.value = false
  }
}

function startAction(next: Action) {
  focusReturn = document.activeElement instanceof HTMLElement ? document.activeElement : null
  reason.value = ''
  issue.value = ''
  notice.value = ''
  action.value = next
}

function closeAction() {
  action.value = null
  issue.value = ''
  void nextTick(() => focusReturn?.focus())
}

async function executeAction() {
  const op = action.value
  const campaign = selected.value
  if (!op || !campaign || busy.value) return
  busy.value = true
  issue.value = ''
  try {
    if (op === 'publish' || op === 'end') {
      const result = await campaignApi.changeStatus(mallId.value, campaign.id, op)
      selectCampaign(result, true)
      await list.load()
    } else if (submission.value) {
      if (op === 'reject' && !reason.value.trim()) {
        issue.value = '请填写驳回原因。'
        return
      }
      if (op === 'offline') {
        submission.value = await campaignApi.mallOffline(mallId.value, campaign.id, submission.value.id)
      } else {
        submission.value = await campaignApi.review(mallId.value, campaign.id, submission.value.id, op === 'approve',
          op === 'reject' ? reason.value.trim() : undefined)
      }
      await submissions.load()
    }
    notice.value = {
      publish: '大促已发布。', end: '大促已结束。', approve: '商品报名已通过。',
      reject: '商品报名已驳回。', offline: '商品已下架。',
    }[op]
    closeAction()
    void nextTick(() => (submission.value ? submissionHeading.value : details.value)?.focus())
  } catch (failure) {
    issue.value = errorMessage(failure, '操作失败，请重试。')
  } finally {
    busy.value = false
  }
}

async function refresh() {
  await list.load()
  if (selected.value && !error.value) {
    selected.value = rows.value.find(item => item.id === selected.value?.id) ?? selected.value
    await submissions.load()
    if (submission.value) submission.value = submitted.value.find(item => item.id === submission.value?.id) ?? submission.value
  }
}

async function loadGrants(history = grantCursors.value) {
  if (!access.value?.canManageGrants) return
  grantsRequest?.abort()
  const request = new AbortController()
  grantsRequest = request
  showingGrants.value = true
  grantsLoading.value = true
  grantsError.value = ''
  try {
    const result = await campaignApi.grants(mallId.value, history.at(-1) ?? '0', 21, request.signal)
    if (!request.signal.aborted) {
      grants.value = result.slice(0, 20)
      grantCursors.value = history
      grantHasNext.value = result.length > 20
    }
  } catch (failure) {
    if (!request.signal.aborted) grantsError.value = errorMessage(failure, '授权列表加载失败，请重试。')
  } finally {
    if (grantsRequest === request) grantsLoading.value = false
  }
}

async function saveGrant() {
  if (busy.value || !access.value?.canManageGrants) return
  busy.value = true
  grantsError.value = ''
  try {
    await campaignApi.updateGrant(mallId.value, { ...grant.value })
    grant.value = { accountId: '', canPublish: false, canReview: false }
    await loadGrants(['0'])
    notice.value = '商城权限已更新。'
  } catch (failure) {
    grantsError.value = errorMessage(failure, '商城权限保存失败，请重试。')
  } finally {
    busy.value = false
  }
}

onMounted(loadAccess)
onUnmounted(() => {
  window.clearInterval(clock)
  grantsRequest?.abort()
  editorOptionsRequest?.abort()
})
</script>

<template>
  <section class="workflow-view campaign-view" aria-labelledby="mall-campaign-title">
    <header class="workflow-heading">
      <div>
        <h1 id="mall-campaign-title" tabindex="-1">商城大促</h1>
        <p v-if="mallId" class="campaign-heading-context">商城 {{ mallId }}</p>
      </div>
      <div v-if="access" class="workflow-actions">
        <Button variant="secondary" :disabled="busy || loading" @click="refresh"><RefreshCw :size="16" aria-hidden="true" /> 刷新</Button>
        <Button v-if="access.canPublish" :disabled="busy" @click="edit(null)"><Plus :size="16" aria-hidden="true" /> 新建大促</Button>
      </div>
    </header>

    <p v-if="notice" class="workflow-success" role="status">{{ notice }}</p>
    <section v-if="accessLoading || accessError || !access" class="workflow-panel">
      <p v-if="accessLoading" class="workflow-state" role="status">正在加载商城权限</p>
      <div v-else-if="accessError" class="workflow-state">
        <p class="form-error" role="alert">{{ accessError }}</p>
        <Button variant="secondary" @click="loadAccess">重试</Button>
      </div>
      <p v-else class="workflow-state">当前账号没有已授权的商城。</p>
    </section>

    <template v-else>
      <div v-if="session.campaignAccess.length > 1 || access.canManageGrants" class="workflow-actions campaign-manage-toolbar">
        <label v-if="session.campaignAccess.length > 1" class="campaign-scope-select">当前商城
          <select v-model="mallId" class="field-input" :disabled="busy">
            <option v-for="item in session.campaignAccess" :key="item.mallId" :value="item.mallId">{{ item.mallId }}</option>
          </select>
        </label>
        <Button v-if="access.canManageGrants && !showingGrants" variant="secondary" :disabled="busy" @click="loadGrants()">管理授权</Button>
      </div>

      <section v-if="showingGrants" class="workflow-panel workflow-panel-body" aria-labelledby="campaign-grants-title" :aria-busy="grantsLoading">
        <div class="workflow-heading campaign-section-heading">
          <h2 id="campaign-grants-title">商城大促授权</h2>
          <Button variant="secondary" :disabled="busy" @click="showingGrants = false">收起授权</Button>
        </div>
        <p v-if="grantsLoading" role="status">正在加载授权</p>
        <div v-else-if="grants.length" class="campaign-table-frame" tabindex="0" role="region" aria-label="商城运营授权">
          <table class="workflow-table">
            <thead><tr><th scope="col">账号编号</th><th scope="col">活动发布</th><th scope="col">报名审核</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
            <tbody><tr v-for="item in grants" :key="item.accountId">
              <th scope="row" class="technical-id">{{ item.accountId }}</th>
              <td>{{ item.canPublish ? '已授权' : '未授权' }}</td><td>{{ item.canReview ? '已授权' : '未授权' }}</td>
              <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="grant = { ...item }">修改</Button></td>
            </tr></tbody>
          </table>
        </div>
        <div v-if="grantCursors.length > 1 || grantHasNext" class="workflow-actions campaign-form-footer">
          <Button variant="secondary" :disabled="busy || grantsLoading || grantCursors.length <= 1"
            @click="loadGrants(grantCursors.slice(0, -1))">上一页授权</Button>
          <Button variant="secondary" :disabled="busy || grantsLoading || !grantHasNext"
            @click="loadGrants([...grantCursors, grants.at(-1)!.accountId])">下一页授权</Button>
        </div>
        <form class="workflow-form campaign-form-footer" @submit.prevent="saveGrant">
          <label class="field-label">商城账号编号
            <input v-model.trim="grant.accountId" class="field-input" inputmode="numeric" pattern="[1-9][0-9]*" maxlength="19" required :disabled="busy">
          </label>
          <div class="campaign-choice-row">
            <label><input v-model="grant.canPublish" type="checkbox" :disabled="busy"> 活动发布</label>
            <label><input v-model="grant.canReview" type="checkbox" :disabled="busy"> 报名审核</label>
          </div>
          <p v-if="grantsError" class="form-error" role="alert">{{ grantsError }}</p>
          <div class="workflow-actions">
            <Button type="submit" :disabled="busy || grantsLoading">保存授权</Button>
            <Button v-if="grantsError" variant="secondary" :disabled="busy || grantsLoading" @click="loadGrants()">刷新列表</Button>
          </div>
        </form>
      </section>

      <WorkflowList :loading="loading" :error="error" :count="rows.length" :page="cursors.length" :has-next="hasNext"
        empty="本商城暂无大促。" @retry="list.load()" @next="list.next" @previous="list.previous">
        <table class="workflow-table">
          <caption class="sr-only">本商城大促</caption>
          <thead><tr><th scope="col">活动</th><th scope="col" class="workflow-mobile-secondary">活动时间</th><th scope="col">状态</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <th scope="row" class="campaign-subject">{{ row.name }}</th>
              <td class="workflow-mobile-secondary">{{ formatWorkflowTime(row.startAt) }} 至 {{ formatWorkflowTime(row.endAt) }}</td>
              <td><span class="workflow-status" :data-state="row.status">{{ phase(row, now) }}</span></td>
              <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="selectCampaign(row, true)">查看</Button></td>
            </tr>
          </tbody>
        </table>
      </WorkflowList>

      <section v-if="editor" class="workflow-panel workflow-panel-body" aria-labelledby="campaign-edit-title">
        <h2 id="campaign-edit-title" ref="formHeading" tabindex="-1">{{ editor.campaign ? '编辑活动' : '新建大促' }}</h2>
        <CampaignDraftForm v-if="editorOptions || editor.campaign?.status === 'PUBLISHED'"
          :key="editor.campaign?.id ?? 'new'" :campaign="editor.campaign" :options="editorOptions" :busy="busy" :issue="issue"
          :load-audience-tags="loadAudienceTags"
          @submit="save" @cancel="closeEditor" />
        <div v-else class="campaign-form-footer">
          <p v-if="editorOptionsError" class="form-error" role="alert">{{ editorOptionsError }}</p>
          <p v-else class="workflow-state" role="status">正在加载商城可用玩法和优惠方式</p>
          <div class="workflow-actions">
            <Button v-if="editorOptionsError" variant="secondary" @click="loadEditorOptions">重试</Button>
            <Button variant="secondary" @click="closeEditor">取消</Button>
          </div>
        </div>
      </section>

      <section v-else-if="selected" class="workflow-panel workflow-panel-body" aria-labelledby="campaign-detail-title">
        <div class="workflow-heading campaign-section-heading">
          <div><h2 id="campaign-detail-title" ref="details" class="campaign-subject" tabindex="-1">{{ selected.name }}</h2><p class="campaign-heading-context">{{ phase(selected, now) }}</p></div>
          <div class="workflow-actions">
            <template v-if="access.canPublish">
              <Button v-if="selected.status === 'DRAFT'" :disabled="busy" @click="startAction('publish')">发布大促</Button>
              <Button v-if="selected.status !== 'ENDED'" variant="secondary" :disabled="busy" @click="edit(selected)">编辑</Button>
              <Button v-if="selected.status === 'PUBLISHED'" variant="secondary" :disabled="busy" @click="startAction('end')">提前结束</Button>
            </template>
            <Button variant="secondary" :disabled="busy" @click="selectCampaign(null)">收起详情</Button>
          </div>
        </div>
        <CampaignTerms :campaign="selected" />
      </section>

      <MallCampaignEnrollmentReview v-if="selected && !editor && selected.status !== 'DRAFT'"
        :key="`${mallId}:${selected.id}:${selected.status}`" :mall-id="mallId" :campaign="selected"
        :can-review="access.canReview" :can-publish="access.canPublish" />
      <template v-if="selected && !editor && (submitted.length || submittedLoading || submittedError || submittedCursors.length > 1)">
        <header class="workflow-heading campaign-section-heading">
          <h2>{{ access.canReview ? '历史报名审核' : '历史报名' }}</h2>
          <Button variant="secondary" :disabled="submittedLoading || busy" @click="submissions.load()">刷新报名</Button>
        </header>
        <WorkflowList :loading="submittedLoading" :error="submittedError" :count="submitted.length" :page="submittedCursors.length"
          :has-next="submittedHasNext" empty="这场大促暂无商品报名。" @retry="submissions.load()" @next="submissions.next" @previous="submissions.previous">
          <table class="workflow-table">
            <caption class="sr-only">商品报名记录</caption>
            <thead><tr><th scope="col">商品编号</th><th scope="col" class="workflow-mobile-secondary">商铺账号编号</th><th scope="col" class="workflow-mobile-secondary">玩法</th><th scope="col">状态</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
            <tbody>
              <tr v-for="item in submitted" :key="item.id">
                <th scope="row" class="technical-id">{{ item.goodsId }}</th>
                <td class="workflow-mobile-secondary technical-id">{{ item.shopId }}</td>
                <td class="workflow-mobile-secondary">{{ PLAY_LABELS[item.play] }}</td>
                <td><span class="workflow-status" :data-state="item.status">{{ submissionStatus(item) }}</span></td>
                <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="selectSubmission(item)">查看方案</Button></td>
              </tr>
            </tbody>
          </table>
        </WorkflowList>
        <section v-if="submission" class="workflow-panel workflow-panel-body" aria-labelledby="merchant-review-title">
          <div class="workflow-heading campaign-section-heading">
            <h2 id="merchant-review-title" ref="submissionHeading" tabindex="-1">商品报名方案</h2>
            <Button variant="secondary" :disabled="busy" @click="submission = null">收起方案</Button>
          </div>
          <SubmissionTerms :submission="submission" />
          <div v-if="canReviewSubmission || canOfflineSubmission" class="workflow-actions campaign-form-footer">
            <template v-if="canReviewSubmission">
              <Button :disabled="busy" @click="startAction('approve')">整份通过</Button>
              <Button variant="secondary" :disabled="busy" @click="startAction('reject')">驳回报名</Button>
            </template>
            <Button v-if="canOfflineSubmission" variant="secondary" :disabled="busy" @click="startAction('offline')">强制下架</Button>
          </div>
        </section>
      </template>
    </template>

    <ConfigDialog v-if="action" :title="actionLabels[action].title" :description="actionLabels[action].explanation" :busy="busy" @close="closeAction">
      <form class="workflow-form" @submit.prevent="executeAction">
        <label v-if="action === 'reject'" class="field-label">驳回原因
          <textarea v-model="reason" class="field-input" rows="4" maxlength="500" required :disabled="busy" />
        </label>
        <p v-if="issue" class="form-error" role="alert">{{ issue }}</p>
        <div class="workflow-actions">
          <Button type="submit" :variant="action === 'end' || action === 'offline' ? 'danger' : 'primary'" :disabled="busy">
            {{ busy ? '正在处理' : actionLabels[action].title }}
          </Button>
          <Button variant="secondary" :disabled="busy" @click="closeAction">取消</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>
