<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { RouterLink } from 'vue-router'
import { Plus } from 'lucide-vue-next'
import WorkflowList from '../../components/workflows/WorkflowList.vue'
import '../../components/workflows/workflows.css'
import { errorMessage, merchantApi, type MallApplication } from '../../api/merchant'
import { applicationStatus, forgetSubmission, formatApplicationTime, pendingSubmission } from '../../components/onboarding/onboarding'
import { useSessionStore } from '../../stores/session'

const session = useSessionStore()

const PAGE_SIZE = 20
const rows = shallowRef<MallApplication[]>([])
const cursors = ref([0])
const loading = ref(true)
const error = ref('')
const nextPage = ref(false)
const accountId = computed(() => session.merchant?.id)
const pending = ref(accountId.value === undefined ? null : pendingSubmission(accountId.value))
let request: AbortController | undefined

async function load(history = cursors.value) {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  error.value = ''
  try {
    const result = await merchantApi.listApplications(history.at(-1) ?? 0, PAGE_SIZE + 1, current.signal)
    if (current.signal.aborted) return
    rows.value = result.slice(0, PAGE_SIZE)
    nextPage.value = result.length > PAGE_SIZE
    cursors.value = history
  } catch (failure) {
    if (!current.signal.aborted) error.value = errorMessage(failure, '申请列表加载失败，请重试。')
  } finally {
    if (request === current) loading.value = false
  }
}

function next() {
  const last = rows.value.at(-1)
  if (last && nextPage.value) void load([...cursors.value, last.id])
}

function startAfterConflict() {
  if (!pending.value?.conflict || accountId.value === undefined) return
  forgetSubmission(accountId.value)
  pending.value = null
}

onMounted(() => { void load() })
onUnmounted(() => request?.abort())
</script>

<template>
  <section class="merchant-onboarding workflow-view onboarding-workflow" aria-labelledby="applications-title">
    <header class="workflow-heading">
      <div>
        <h1 id="applications-title" tabindex="-1">我的申请</h1>
        <p>提交商城接入资料，查看审核和登记进度。</p>
      </div>
      <RouterLink v-if="!pending?.conflict" :to="{ name: 'merchant-application-create' }" class="button button-primary">
        <Plus v-if="!pending" :size="17" aria-hidden="true" /> {{ pending ? '继续上次提交' : '提交入驻申请' }}
      </RouterLink>
    </header>

    <p v-if="pending && !pending.conflict" class="notice" role="status">上次提交结果待确认。继续提交时将使用原申请资料。</p>
    <div v-if="pending?.conflict" class="notice conflict-notice">
      <p>请先在下方核对上次申请是否已经提交，再决定是否发起新申请。</p>
      <RouterLink
        v-if="!loading && !error" :to="{ name: 'merchant-application-create' }" class="text-link" @click="startAfterConflict"
      >已核对，提交新申请</RouterLink>
    </div>

    <WorkflowList
      :loading="loading" :error="error" :count="rows.length" :page="cursors.length"
      :has-next="nextPage" empty="暂无入驻申请"
      @retry="load()" @previous="load(cursors.slice(0, -1))" @next="next"
    >
      <table class="workflow-table onboarding-table">
        <caption class="sr-only">我提交的商城入驻申请</caption>
        <thead>
          <tr>
            <th scope="col">商城</th>
            <th scope="col">申请状态</th>
            <th scope="col" class="workflow-mobile-secondary">提交时间（北京时间）</th>
            <th scope="col" class="workflow-row-action">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <th scope="row">
              <span class="workflow-identity">
                {{ row.name }}
                <small class="technical-id">申请编号 {{ row.id }}</small>
                <small class="onboarding-compact-time">
                  提交于 <time :datetime="row.createdAt">{{ formatApplicationTime(row.createdAt) }}</time>
                </small>
              </span>
            </th>
            <td><span class="workflow-status" :data-state="row.status">{{ applicationStatus(row) }}</span></td>
            <td class="workflow-mobile-secondary"><time :datetime="row.createdAt">{{ formatApplicationTime(row.createdAt) }}</time></td>
            <td class="workflow-row-action">
              <RouterLink :to="{ name: 'merchant-application', params: { id: row.id } }" class="button button-ghost">
                查看详情
              </RouterLink>
            </td>
          </tr>
        </tbody>
      </table>
    </WorkflowList>
  </section>
</template>
