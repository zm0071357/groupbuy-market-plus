<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ChevronLeft, Plus, RefreshCw } from 'lucide-vue-next'
import { campaignApi, PLAY_LABELS, type Campaign, type Submission, type SubmissionDraft } from '../../api/campaign'
import { errorMessage, merchantApi, type Shop } from '../../api/merchant'
import Button from '../../components/ui/Button.vue'
import ConfigDialog from '../../components/config/ConfigDialog.vue'
import WorkflowList from '../../components/workflows/WorkflowList.vue'
import { formatWorkflowTime } from '../../components/workflows/workflowDisplay'
import CampaignTerms from '../../components/campaigns/CampaignTerms.vue'
import SubmissionForm from '../../components/campaigns/SubmissionForm.vue'
import SubmissionTerms from '../../components/campaigns/SubmissionTerms.vue'
import { inEnrollment, phase, submissionStatus } from '../../components/campaigns/campaignDisplay'
import { useCampaignList } from '../../components/campaigns/useCampaignList'
import '../../components/workflows/workflows.css'
import '../../components/campaigns/campaigns.css'

const route = useRoute()
const shopId = computed(() => String(route.params.id))
const shop = ref<Shop | null>(null)
const shopLoading = ref(false)
const shopError = ref('')
let shopRequest: AbortController | undefined

const campaigns = useCampaignList((after, limit, signal) => campaignApi.listShop(shopId.value, after, limit, signal))
const { rows, cursors, loading, error, hasNext } = campaigns
const selected = ref<Campaign | null>(null)
const submissions = useCampaignList((after, limit, signal) =>
  campaignApi.listShopSubmissions(shopId.value, selected.value!.id, after, limit, signal))
const { rows: submitted, cursors: submittedCursors, loading: submittedLoading,
  error: submittedError, hasNext: submittedHasNext } = submissions
const submission = ref<Submission | null>(null)
const editor = ref<{ item: Submission | null } | null>(null)
const busy = ref(false)
const issue = ref('')
const notice = ref('')
const detailHeading = ref<HTMLHeadingElement | null>(null)
const formHeading = ref<HTMLHeadingElement | null>(null)
const submissionHeading = ref<HTMLHeadingElement | null>(null)
const now = ref(Date.now())
const clock = window.setInterval(() => { now.value = Date.now() }, 1000)
let focusReturn: HTMLElement | null = null

type Action = 'withdraw' | 'offline'
const action = ref<Action | null>(null)
const actionDescriptions: Record<Action, { title: string; description: string }> = {
  withdraw: { title: '撤回商品报名', description: '撤回后该商品退出本场活动，无法重新报名。' },
  offline: { title: '下架活动商品', description: '该商品停止接受新开团和参团，本场无法恢复。其他商品继续参加。' },
}

const enrolling = computed(() => selected.value !== null && inEnrollment(selected.value, now.value))
const canEditSubmission = computed(() => enrolling.value
  && (submission.value?.status === 'PENDING' || submission.value?.status === 'REJECTED'))
const canWithdraw = computed(() => submission.value?.status === 'APPROVED'
  && selected.value?.status === 'PUBLISHED' && now.value < Date.parse(selected.value.startAt))
const canOffline = computed(() => submission.value && selected.value?.status === 'PUBLISHED'
  && now.value >= Date.parse(selected.value.startAt) && now.value < Date.parse(selected.value.endAt)
  && (submission.value.status === 'ACTIVE' || submission.value.status === 'APPROVED' || submission.value.offlinePending))

async function loadShop() {
  shopRequest?.abort()
  const request = new AbortController()
  shopRequest = request
  shopLoading.value = true
  shopError.value = ''
  try {
    const result = await merchantApi.getShop(shopId.value, request.signal)
    if (!request.signal.aborted) {
      shop.value = result
      void campaigns.load()
    }
  } catch (failure) {
    if (!request.signal.aborted) shopError.value = errorMessage(failure, '商铺信息加载失败，请重试。')
  } finally {
    if (shopRequest === request) shopLoading.value = false
  }
}

function selectCampaign(campaign: Campaign | null, focus = false) {
  selected.value = campaign
  submission.value = null
  editor.value = null
  submissions.clear()
  if (campaign) void submissions.load()
  if (campaign && focus) void nextTick(() => detailHeading.value?.focus())
}

async function refresh() {
  const currentCampaign = selected.value?.id
  await campaigns.load()
  if (currentCampaign && selected.value?.id === currentCampaign && !error.value) {
    selected.value = rows.value.find(item => item.id === currentCampaign) ?? selected.value
    await submissions.load()
    if (submission.value) {
      submission.value = submitted.value.find(item => item.id === submission.value?.id) ?? submission.value
    }
  }
}

function showSubmission(item: Submission) {
  editor.value = null
  submission.value = item
  void nextTick(() => submissionHeading.value?.focus())
}

function edit(item: Submission | null) {
  focusReturn = document.activeElement instanceof HTMLElement ? document.activeElement : null
  editor.value = { item }
  issue.value = ''
  void nextTick(() => formHeading.value?.focus())
}

function closeEditor() {
  editor.value = null
  issue.value = ''
  void nextTick(() => focusReturn?.focus())
}

async function save(draft: SubmissionDraft) {
  if (!selected.value || busy.value) return
  busy.value = true
  issue.value = ''
  try {
    const result = await campaignApi.submit(shopId.value, selected.value.id, draft)
    showSubmission(result)
    notice.value = '商品方案已提交审核。'
    await submissions.load(['0'])
  } catch (failure) {
    issue.value = errorMessage(failure, '方案提交失败，请重试。')
  } finally {
    busy.value = false
  }
}

function confirm(next: Action) {
  focusReturn = document.activeElement instanceof HTMLElement ? document.activeElement : null
  issue.value = ''
  action.value = next
}

function closeAction() {
  action.value = null
  issue.value = ''
  void nextTick(() => focusReturn?.focus())
}

async function applyAction() {
  const op = action.value
  if (!op || !selected.value || !submission.value || busy.value) return
  issue.value = ''
  busy.value = true
  try {
    submission.value = await campaignApi.changeShopSubmission(shopId.value, selected.value.id, submission.value.id, op)
    notice.value = op === 'withdraw' ? '商品已退出本场活动。' : '活动商品已下架。'
    closeAction()
    void nextTick(() => submissionHeading.value?.focus())
    await submissions.load()
  } catch (failure) {
    issue.value = errorMessage(failure, '操作失败，请重试。')
  } finally {
    busy.value = false
  }
}

watch(shopId, () => {
  shop.value = null
  notice.value = ''
  issue.value = ''
  action.value = null
  campaigns.clear()
  selectCampaign(null)
  void loadShop()
}, { immediate: true })

onUnmounted(() => {
  shopRequest?.abort()
  window.clearInterval(clock)
})
</script>

<template>
  <section class="workflow-view campaign-view" aria-labelledby="shop-campaign-title">
    <RouterLink :to="{ name: 'merchant-shop', params: { id: shopId } }" class="workflow-list-link">
      <ChevronLeft :size="16" aria-hidden="true" /> 商铺工作区
    </RouterLink>
    <header class="workflow-heading campaign-shop-heading">
      <div><h1 id="shop-campaign-title" tabindex="-1">大促报名</h1><p v-if="shop" class="campaign-heading-context">{{ shop.shopName }}</p></div>
      <Button v-if="shop" variant="secondary" :disabled="loading || submittedLoading || busy" @click="refresh">
        <RefreshCw :size="16" aria-hidden="true" /> 刷新
      </Button>
    </header>

    <p v-if="notice" class="workflow-success" role="status">{{ notice }}</p>
    <section v-if="shopLoading || shopError" class="workflow-panel">
      <p v-if="shopLoading" class="workflow-state" role="status">正在加载商铺</p>
      <div v-else class="workflow-state">
        <p class="form-error" role="alert">{{ shopError }}</p>
        <Button variant="secondary" @click="loadShop">重试</Button>
      </div>
    </section>

    <template v-else-if="shop">
      <WorkflowList :loading="loading" :error="error" :count="rows.length" :page="cursors.length" :has-next="hasNext"
        empty="本商城暂无已发布的大促。" @retry="campaigns.load()" @previous="campaigns.previous" @next="campaigns.next">
        <table class="workflow-table">
          <caption class="sr-only">本商城大促</caption>
          <thead><tr><th scope="col">活动</th><th scope="col" class="workflow-mobile-secondary">报名截止</th><th scope="col">状态</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
          <tbody>
            <tr v-for="item in rows" :key="item.id">
              <th scope="row" class="campaign-subject">{{ item.name }}</th>
              <td class="workflow-mobile-secondary">{{ formatWorkflowTime(item.enrollEnd) }}</td>
              <td>{{ phase(item, now) }}</td>
              <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="selectCampaign(item, true)">查看</Button></td>
            </tr>
          </tbody>
        </table>
      </WorkflowList>

      <template v-if="selected">
        <section class="workflow-panel workflow-panel-body" aria-labelledby="shop-campaign-detail">
          <div class="workflow-heading campaign-section-heading">
            <div><h2 id="shop-campaign-detail" ref="detailHeading" class="campaign-subject" tabindex="-1">{{ selected.name }}</h2><p class="campaign-heading-context">{{ phase(selected, now) }}</p></div>
            <div class="workflow-actions">
              <Button v-if="enrolling" :disabled="busy || Boolean(editor)" @click="edit(null)"><Plus :size="16" aria-hidden="true" /> 报名商品</Button>
              <Button variant="secondary" :disabled="busy" @click="selectCampaign(null)">收起详情</Button>
            </div>
          </div>
          <CampaignTerms :campaign="selected" />
        </section>

        <section v-if="editor" class="workflow-panel workflow-panel-body" aria-labelledby="shop-campaign-form-title">
          <h2 id="shop-campaign-form-title" ref="formHeading" tabindex="-1">{{ editor.item ? '修改报名方案' : '报名商品' }}</h2>
          <SubmissionForm :key="editor.item?.id ?? 'new'" :shop-id="shopId" :campaign="selected" :existing="editor.item"
            :busy="busy" :issue="issue" @submit="save" @cancel="closeEditor" />
        </section>
        <template v-else>
          <div class="workflow-heading campaign-section-heading"><h2>本店报名</h2></div>
          <WorkflowList :loading="submittedLoading" :error="submittedError" :count="submitted.length" :page="submittedCursors.length"
            :has-next="submittedHasNext" empty="本店还没有报名这场大促。" @retry="submissions.load()" @previous="submissions.previous" @next="submissions.next">
            <table class="workflow-table">
              <caption class="sr-only">本店商品报名</caption>
              <thead><tr><th scope="col">商品编号</th><th scope="col" class="workflow-mobile-secondary">玩法</th><th scope="col">状态</th><th scope="col" class="workflow-row-action">操作</th></tr></thead>
              <tbody>
                <tr v-for="item in submitted" :key="item.id">
                  <th scope="row" class="technical-id">{{ item.goodsId }}</th>
                  <td class="workflow-mobile-secondary">{{ PLAY_LABELS[item.play] }}</td>
                  <td><span class="workflow-status" :data-state="item.status">{{ submissionStatus(item) }}</span></td>
                  <td class="workflow-row-action"><Button variant="secondary" :disabled="busy" @click="showSubmission(item)">查看方案</Button></td>
                </tr>
              </tbody>
            </table>
          </WorkflowList>
          <section v-if="submission" class="workflow-panel workflow-panel-body" aria-labelledby="shop-submission-title">
            <div class="workflow-heading campaign-section-heading">
              <h2 id="shop-submission-title" ref="submissionHeading" tabindex="-1">商品报名方案</h2>
              <Button variant="secondary" :disabled="busy" @click="submission = null">收起方案</Button>
            </div>
            <SubmissionTerms :submission="submission" />
            <div v-if="canEditSubmission || canWithdraw || canOffline" class="workflow-actions campaign-form-footer">
              <Button v-if="canEditSubmission" :disabled="busy" @click="edit(submission)">修改并重新提交</Button>
              <Button v-if="canWithdraw" variant="secondary" :disabled="busy" @click="confirm('withdraw')">撤回报名</Button>
              <Button v-if="canOffline" variant="secondary" :disabled="busy" @click="confirm('offline')">下架商品</Button>
            </div>
          </section>
        </template>
      </template>
    </template>

    <ConfigDialog v-if="action" :title="actionDescriptions[action].title" :description="actionDescriptions[action].description" :busy="busy" @close="closeAction">
      <form class="workflow-form" @submit.prevent="applyAction">
        <p v-if="issue" class="form-error" role="alert">{{ issue }}</p>
        <div class="workflow-actions">
          <Button type="submit" variant="danger" :disabled="busy">{{ busy ? '正在处理' : actionDescriptions[action].title }}</Button>
          <Button variant="secondary" :disabled="busy" @click="closeAction">取消</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>

<style scoped>
.campaign-shop-heading { margin-top: .625rem; }
</style>
