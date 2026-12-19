<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { RefreshCw } from 'lucide-vue-next'
import { mallRecoveryApi, type Transfer } from '../api/developer-malls'
import ConfigDialog from '../components/config/ConfigDialog.vue'
import Button from '../components/ui/Button.vue'
import DeveloperListState from '../components/developer-malls/DeveloperListState.vue'
import { useCursorPage, developerMallError } from '../components/developer-malls/useCursorPage'
import { transferLabels } from '../components/developer-malls/display'
import { formatWorkflowTime } from '../components/workflows/workflowDisplay'
import '../components/workflows/workflows.css'
import '../components/developer-malls/developer-malls.css'

const status = ref<Transfer['status'] | 'ALL'>('PENDING_REVIEW')
const { rows, after, loading, error, load } = useCursorPage((cursor, signal) => mallRecoveryApi.list(cursor, status.value, signal))
const selected = ref<{ transfer: Transfer; approved: boolean } | null>(null)
const reason = ref('')
const busy = ref(false)
const actionError = ref('')
const success = ref('')
const heading = ref<HTMLElement | null>(null)
let trigger: HTMLElement | null = null

function review(transfer: Transfer, approved: boolean, event: MouseEvent) {
  trigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  selected.value = { transfer, approved }
  reason.value = ''
  actionError.value = ''
  success.value = ''
}

function close() {
  if (busy.value) return
  selected.value = null
  void nextTick(() => trigger?.isConnected ? trigger.focus() : heading.value?.focus())
}

async function submit() {
  const current = selected.value
  if (busy.value || !current || !reason.value.trim()) return
  busy.value = true
  actionError.value = ''
  try {
    await mallRecoveryApi.review(current.transfer.id, current.approved, reason.value.trim())
    success.value = current.approved ? '核验已通过，等待接任人确认。' : '申诉已驳回。'
    await load()
    busy.value = false
    close()
  } catch (failure) {
    actionError.value = developerMallError(failure, '核验提交失败，请刷新申诉列表后重试。')
  } finally {
    busy.value = false
  }
}

watch(status, () => void load(), { immediate: true })
</script>

<template>
  <section class="developer-view workflow-view onboarding-workflow" aria-labelledby="mall-recovery-title">
    <header class="workflow-heading">
      <h1 id="mall-recovery-title" ref="heading" tabindex="-1">负责人交接申诉</h1>
      <Button variant="secondary" :disabled="loading || busy" @click="load()">
        <RefreshCw :size="15" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <p v-if="success" class="workflow-success" role="status">{{ success }}</p>
    <section class="workflow-panel" aria-label="交接申诉列表">
      <div class="workflow-filters">
        <label>申诉状态
          <select v-model="status" class="field-input" :disabled="busy">
            <option value="PENDING_REVIEW">待核验</option>
            <option value="AWAITING_ACCEPTANCE">待接任</option>
            <option value="ACCEPTED">已接任</option>
            <option value="REJECTED">已驳回</option>
            <option value="ALL">全部状态</option>
          </select>
        </label>
      </div>
      <DeveloperListState :count="rows.length" :loading="loading" :error="error" :after="after"
        empty="当前筛选下暂无交接申诉。" @refresh="load()" @more="load(true)">
        <ul class="developer-rows">
          <li v-for="transfer in rows" :key="transfer.id" class="developer-row">
            <div>
              <strong class="developer-row-title">{{ transfer.mallName }}</strong>
              <span class="developer-row-meta">
                <span class="technical-id">{{ transfer.mallId }}</span> · 申诉账号 {{ transfer.toAccountId }}
              </span>
              <div class="onboarding-recovery-meta">
                <time class="developer-row-meta" :datetime="transfer.createdAt">{{ formatWorkflowTime(transfer.createdAt) }}</time>
                <span class="workflow-status" :data-state="transfer.status">{{ transferLabels[transfer.status] }}</span>
              </div>
            </div>
            <div v-if="transfer.status === 'PENDING_REVIEW'" class="developer-row-actions">
              <Button variant="ghost" :disabled="busy" @click="review(transfer, false, $event)">驳回</Button>
              <Button variant="secondary" :disabled="busy" @click="review(transfer, true, $event)">核验通过</Button>
            </div>
            <dl class="developer-row-note">
              <dt>商城归属证明</dt><dd>{{ transfer.evidence || '—' }}</dd>
            </dl>
            <dl v-if="transfer.reviewNote" class="developer-row-note">
              <dt>核验说明</dt><dd>{{ transfer.reviewNote }}</dd>
            </dl>
          </li>
        </ul>
      </DeveloperListState>
    </section>
    <ConfigDialog v-if="selected" :title="selected.approved ? '核验通过' : '驳回申诉'"
      :description="selected.approved ? '确认已核验商城归属证明。通过后，申诉人可以确认接任。' : '驳回原因将反馈给申诉人。'"
      :busy="busy" @close="close">
      <form class="workflow-form" @submit.prevent="submit">
        <p class="developer-row-title">{{ selected.transfer.mallName }}</p>
        <label class="field-label">{{ selected.approved ? '核验说明' : '驳回原因' }}
          <textarea v-model="reason" class="field-input" rows="4" maxlength="500" required :disabled="busy" />
        </label>
        <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
        <div class="workflow-actions onboarding-dialog-actions">
          <Button variant="secondary" :disabled="busy" @click="close">取消</Button>
          <Button :variant="selected.approved ? 'primary' : 'danger'" type="submit" :disabled="busy || !reason.trim()">
            {{ busy ? '正在提交…' : (selected.approved ? '核验通过' : '驳回申诉') }}
          </Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>
