<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { useRouter } from 'vue-router'
import { developerMallsApi, type Invitation, type Transfer } from '../../api/developer-malls'
import ConfigDialog from '../../components/config/ConfigDialog.vue'
import Button from '../../components/ui/Button.vue'
import DeveloperListState from '../../components/developer-malls/DeveloperListState.vue'
import { useCursorPage, developerMallError } from '../../components/developer-malls/useCursorPage'
import { permissionText, transferLabels } from '../../components/developer-malls/display'
import { formatWorkflowTime } from '../../components/workflows/workflowDisplay'
import '../../components/developer-malls/developer-malls.css'

const router = useRouter()
const invitations = useCursorPage(developerMallsApi.invitations)
const transfers = useCursorPage(developerMallsApi.transfers)
const recoveries = useCursorPage(developerMallsApi.recoveryRequests)
const mallId = ref('')
const evidence = ref('')
const error = ref('')
const notice = ref('')
const busy = ref(false)
const review = ref<Transfer | null>(null)
const dialogError = ref('')
const heading = ref<HTMLElement | null>(null)
let trigger: HTMLElement | null = null

async function acceptInvitation(invitation: Invitation) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await developerMallsApi.acceptInvitation(invitation.id)
    await router.push({ name: 'developer-mall', params: { mallId: invitation.mallId } })
  } catch (failure) {
    error.value = developerMallError(failure, '无法接受邀请。请确认邀请仍有效后重试。')
    await invitations.load()
  } finally {
    busy.value = false
  }
}

function reviewTransfer(transfer: Transfer, event: MouseEvent) {
  trigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  dialogError.value = ''
  review.value = transfer
}

function closeReview() {
  if (busy.value) return
  review.value = null
  void nextTick(() => trigger?.isConnected ? trigger.focus() : heading.value?.focus())
}

async function acceptTransfer() {
  const transfer = review.value
  if (busy.value || !transfer) return
  busy.value = true
  dialogError.value = ''
  try {
    await developerMallsApi.acceptTransfer(transfer.id)
    await router.push({ name: 'developer-mall', params: { mallId: transfer.mallId } })
  } catch (failure) {
    dialogError.value = developerMallError(failure, '接任失败，请核对交接状态后重试。')
    await transfers.load()
  } finally {
    busy.value = false
  }
}

async function submitRecovery() {
  if (busy.value || !mallId.value.trim() || !evidence.value.trim()) return
  busy.value = true
  notice.value = ''
  error.value = ''
  try {
    await developerMallsApi.requestRecovery(mallId.value.trim(), evidence.value.trim())
    mallId.value = ''
    evidence.value = ''
    notice.value = '申诉已提交，可在「我的申诉」查看核验进度。'
    await recoveries.load()
  } catch (failure) {
    error.value = developerMallError(failure, '提交申诉失败，请重试。')
  } finally {
    busy.value = false
  }
}

void invitations.load()
void transfers.load()
void recoveries.load()
</script>

<template>
  <section class="developer-page" aria-labelledby="collaboration-title">
    <header class="developer-heading">
      <h1 id="collaboration-title" ref="heading" tabindex="-1">邀请与交接</h1>
    </header>
    <p v-if="notice" class="developer-feedback" role="status">{{ notice }}</p>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <div class="developer-queue">
      <section class="developer-section" aria-labelledby="incoming-invitations">
        <div class="developer-section-heading"><h2 id="incoming-invitations">待接受邀请</h2></div>
        <DeveloperListState :count="invitations.rows.value.length" :loading="invitations.loading.value" :error="invitations.error.value"
          :after="invitations.after.value" empty="当前邮箱没有待接受的邀请。" @refresh="invitations.load()" @more="invitations.load(true)">
          <ul class="developer-rows">
            <li v-for="invitation in invitations.rows.value" :key="invitation.id" class="developer-row">
              <div>
                <strong class="developer-row-title">{{ invitation.mallName }}</strong>
                <span class="developer-row-meta">{{ permissionText(invitation.permissions) }}</span>
                <span class="developer-row-meta">有效至 <time :datetime="invitation.expiresAt">{{ formatWorkflowTime(invitation.expiresAt) }}</time></span>
              </div>
              <div class="developer-row-actions">
                <Button variant="secondary" :disabled="busy" @click="acceptInvitation(invitation)">接受邀请</Button>
              </div>
            </li>
          </ul>
        </DeveloperListState>
      </section>
      <section class="developer-section" aria-labelledby="incoming-transfers">
        <div class="developer-section-heading"><h2 id="incoming-transfers">待确认接任</h2></div>
        <DeveloperListState :count="transfers.rows.value.length" :loading="transfers.loading.value" :error="transfers.error.value"
          :after="transfers.after.value" empty="暂无需要你确认的负责人交接。" @refresh="transfers.load()" @more="transfers.load(true)">
          <ul class="developer-rows">
            <li v-for="transfer in transfers.rows.value" :key="transfer.id" class="developer-row">
              <div>
                <strong class="developer-row-title">{{ transfer.mallName }}</strong>
                <span class="developer-row-meta">{{ transfer.type === 'RECOVERY' ? '申诉核验已通过' : '现任负责人发起' }} · {{ transferLabels[transfer.status] }}</span>
              </div>
              <div class="developer-row-actions">
                <Button variant="secondary" :disabled="busy" @click="reviewTransfer(transfer, $event)">查看接任</Button>
              </div>
            </li>
          </ul>
        </DeveloperListState>
      </section>
    </div>
    <section class="developer-section developer-settings" aria-labelledby="request-recovery">
      <div class="developer-section-copy">
        <h2 id="request-recovery">申诉交接</h2>
        <p>现任负责人无法办理交接时，提交商城归属证明，由团一团运营核验。</p>
      </div>
      <form class="developer-form" @submit.prevent="submitRecovery">
        <label class="field-label">商城编号
          <input v-model="mallId" class="field-input technical-id" maxlength="32" spellcheck="false" required :disabled="busy" />
        </label>
        <label class="field-label">商城归属证明
          <textarea v-model="evidence" class="field-input" rows="4" maxlength="1000" placeholder="说明你与商城的关系，并提供可供核验的资料。" required :disabled="busy" />
        </label>
        <div class="developer-actions">
          <Button type="submit" :disabled="busy || !mallId.trim() || !evidence.trim()">提交申诉</Button>
        </div>
      </form>
    </section>
    <section class="developer-section" aria-labelledby="recovery-history">
      <div class="developer-section-heading"><h2 id="recovery-history">我的申诉</h2></div>
      <DeveloperListState :count="recoveries.rows.value.length" :loading="recoveries.loading.value" :error="recoveries.error.value"
        :after="recoveries.after.value" empty="暂无历史申诉。" @refresh="recoveries.load()" @more="recoveries.load(true)">
        <ul class="developer-rows">
          <li v-for="transfer in recoveries.rows.value" :key="transfer.id" class="developer-row">
            <div>
              <strong class="developer-row-title">{{ transfer.mallName }}</strong>
              <span class="developer-row-meta">{{ transferLabels[transfer.status] }} ·
                <time :datetime="transfer.createdAt">{{ formatWorkflowTime(transfer.createdAt) }}</time>
              </span>
            </div>
            <dl v-if="transfer.reviewNote" class="developer-row-note">
              <dt>核验说明</dt><dd>{{ transfer.reviewNote }}</dd>
            </dl>
          </li>
        </ul>
      </DeveloperListState>
    </section>
    <ConfigDialog v-if="review" title="确认接任"
      :description="review.type === 'RECOVERY' ? '接任完成后，原负责人在该商城的成员关系将移除。' : '接任完成后，原负责人保留普通成员身份，原管理权限清空。'"
      :busy="busy" @close="closeReview">
      <p class="developer-row-title">{{ review.mallName }}</p>
      <p v-if="dialogError" class="form-error" role="alert">{{ dialogError }}</p>
      <div class="developer-dialog-actions">
        <Button variant="secondary" :disabled="busy" @click="closeReview">取消</Button>
        <Button :disabled="busy" @click="acceptTransfer">{{ busy ? '正在接任…' : '确认接任' }}</Button>
      </div>
    </ConfigDialog>
  </section>
</template>
