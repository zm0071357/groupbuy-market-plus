<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, shallowRef } from 'vue'
import { RouterLink } from 'vue-router'
import { ChevronLeft, ChevronRight, Plus } from 'lucide-vue-next'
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
  <section class="merchant-onboarding" aria-labelledby="applications-title">
    <header class="page-heading">
      <div>
        <h1 id="applications-title" tabindex="-1">商城入驻</h1>
        <p>提交商城接入资料，查看审核和开通进度。</p>
      </div>
      <RouterLink v-if="!pending?.conflict" :to="{ name: 'merchant-application-create' }" class="button button-primary">
        <Plus v-if="!pending" :size="17" aria-hidden="true" /> {{ pending ? '继续上次提交' : '提交入驻申请' }}
      </RouterLink>
    </header>

    <p v-if="pending && !pending.conflict" class="notice" role="status">上次提交结果待确认。继续提交时将使用原申请资料。</p>
    <div v-if="pending?.conflict" class="notice conflict-notice">
      <p>上次提交存在冲突。请先在下方核对已有申请，再决定是否发起新申请。</p>
      <RouterLink
        v-if="!loading && !error" :to="{ name: 'merchant-application-create' }" class="text-link" @click="startAfterConflict"
      >已核对，提交新申请</RouterLink>
    </div>

    <section class="sheet application-list" aria-labelledby="own-applications" :aria-busy="loading">
      <h2 id="own-applications">我的申请</h2>
      <p v-if="loading" class="list-state" role="status">正在加载申请</p>
      <div v-else-if="error" class="list-state">
        <p class="field-error" role="alert">{{ error }}</p>
        <button type="button" class="button button-secondary" @click="load()">重试</button>
      </div>
      <div v-else-if="!rows.length" class="list-state">
        <p>暂无申请</p>
        <p class="muted">提交入驻申请后，可在这里查看申请编号和办理进度。</p>
      </div>
      <template v-else>
        <table class="application-table">
          <caption class="sr-only">我提交的商城入驻申请</caption>
          <thead>
            <tr><th scope="col">商城</th><th scope="col">申请状态</th><th scope="col" class="submitted-at">提交时间（北京时间）</th><th scope="col">操作</th></tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="row.id">
              <th scope="row">
                <span>{{ row.name }}</span>
                <small>申请编号 <span class="technical-id">{{ row.id }}</span></small>
                <small class="submitted-at-compact">提交于 <time :datetime="row.createdAt">{{ formatApplicationTime(row.createdAt) }}</time></small>
              </th>
              <td><span class="status" :data-status="row.status">{{ applicationStatus(row) }}</span></td>
              <td class="submitted-at"><time :datetime="row.createdAt">{{ formatApplicationTime(row.createdAt) }}</time></td>
              <td><RouterLink :to="{ name: 'merchant-application', params: { id: row.id } }" class="text-link">查看详情</RouterLink></td>
            </tr>
          </tbody>
        </table>
      </template>
      <footer v-if="!loading && !error && (cursors.length > 1 || nextPage)" class="pagination">
        <span>第 {{ cursors.length }} 页</span>
        <div class="actions">
          <button type="button" class="button button-secondary" :disabled="cursors.length === 1" @click="load(cursors.slice(0, -1))">
            <ChevronLeft :size="16" aria-hidden="true" /> 上一页
          </button>
          <button type="button" class="button button-secondary" :disabled="!nextPage" @click="next">
            下一页 <ChevronRight :size="16" aria-hidden="true" />
          </button>
        </div>
      </footer>
    </section>
  </section>
</template>
