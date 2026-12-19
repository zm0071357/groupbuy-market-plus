<script setup lang="ts">
import { UserRoundPlus } from 'lucide-vue-next'
import { computed, nextTick, ref } from 'vue'
import { developerMallsApi, type MallMember, type MallPermission } from '../../api/developer-malls'
import ConfigDialog from '../config/ConfigDialog.vue'
import Button from '../ui/Button.vue'
import { formatWorkflowTime } from '../workflows/workflowDisplay'
import DeveloperListState from './DeveloperListState.vue'
import PermissionFields from './PermissionFields.vue'
import { invitationLabels, permissionText, transferLabels } from './display'
import { developerMallError, useCursorPage } from './useCursorPage'

const props = defineProps<{ mallId: string }>()
const members = useCursorPage((after, signal) => developerMallsApi.members(props.mallId, after, signal))
const invitations = useCursorPage((after, signal) => developerMallsApi.mallInvitations(props.mallId, after, signal))
const transfers = useCursorPage((after, signal) => developerMallsApi.mallTransfers(props.mallId, after, signal))

type Action =
  | { kind: 'invite' }
  | { kind: 'permissions' | 'transfer' | 'remove', member: MallMember }
  | { kind: 'revoke' | 'cancel', id: string }

const dialogCopy = {
  invite: { title: '邀请开发者', description: '填写受邀人的邮箱并勾选商城权限。对方可以用同一邮箱注册并接受邀请，有效期 72 小时。' },
  permissions: { title: '调整商城权限', description: '权限变更后立即生效。' },
  transfer: { title: '发起负责人交接', description: '接任人确认后，原负责人保留成员身份，原管理权限清空。' },
  remove: { title: '移除成员', description: '成员将失去这个商城的访问权限。' },
  revoke: { title: '撤回邀请', description: '撤回后，受邀人无法再接受该邀请。' },
  cancel: { title: '撤销负责人交接', description: '撤销后，接任人无法再确认接任。' },
}

const action = ref<Action | null>(null)
const email = ref('')
const permissionDraft = ref<MallPermission[]>([])
const busy = ref(false)
const actionError = ref('')
const success = ref('')
const heading = ref<HTMLElement | null>(null)
let trigger: HTMLElement | null = null
const dialog = computed(() => action.value ? dialogCopy[action.value.kind] : null)
const memberName = computed(() => action.value && 'member' in action.value ? action.value.member.displayName : '')

function start(next: Action, event: MouseEvent) {
  trigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  actionError.value = ''
  success.value = ''
  email.value = ''
  permissionDraft.value = next.kind === 'permissions' ? [...next.member.permissions] : []
  action.value = next
}

function close() {
  if (busy.value) return
  action.value = null
  void nextTick(() => trigger?.isConnected ? trigger.focus() : heading.value?.focus())
}

async function submit() {
  const current = action.value
  if (!current || busy.value) return
  busy.value = true
  actionError.value = ''
  try {
    switch (current.kind) {
      case 'invite':
        await developerMallsApi.sendInvitation(props.mallId, email.value.trim(), permissionDraft.value)
        success.value = '已创建邀请。受邀人登录后可在「邀请与交接」接受。'
        await invitations.load()
        break
      case 'permissions':
        await developerMallsApi.setPermissions(props.mallId, current.member.accountId, permissionDraft.value)
        success.value = '商城权限已更新。'
        await members.load()
        break
      case 'transfer':
        await developerMallsApi.startTransfer(props.mallId, current.member.accountId)
        success.value = '已发起交接，等待新负责人确认。'
        await transfers.load()
        break
      case 'remove':
        await developerMallsApi.removeMember(props.mallId, current.member.accountId)
        success.value = '成员已移除。'
        await members.load()
        break
      case 'revoke':
        await developerMallsApi.revokeInvitation(props.mallId, current.id)
        success.value = '邀请已撤回。'
        await invitations.load()
        break
      case 'cancel':
        await developerMallsApi.cancelTransfer(props.mallId, current.id)
        success.value = '负责人交接已撤销。'
        await transfers.load()
        break
    }
    busy.value = false
    close()
  } catch (failure) {
    actionError.value = developerMallError(failure, '操作失败，请刷新商城状态后重试。')
  } finally {
    busy.value = false
  }
}

void members.load()
void invitations.load()
void transfers.load()
</script>

<template>
  <p v-if="success" class="developer-feedback" role="status">{{ success }}</p>
  <section class="developer-section" aria-labelledby="mall-team-title">
    <div class="developer-section-heading">
      <h2 id="mall-team-title" ref="heading" tabindex="-1">开发者成员</h2>
      <Button variant="secondary" @click="start({ kind: 'invite' }, $event)">
        <UserRoundPlus :size="16" aria-hidden="true" /> 邀请开发者
      </Button>
    </div>
    <DeveloperListState :count="members.rows.value.length" :loading="members.loading.value" :error="members.error.value"
      :after="members.after.value" empty="暂无成员。" @refresh="members.load()" @more="members.load(true)">
      <ul class="developer-rows">
        <li v-for="member in members.rows.value" :key="member.accountId" class="developer-row">
          <div>
            <div class="developer-row-identity">
              <strong class="developer-row-title">{{ member.displayName }}</strong>
              <span v-if="member.owner" class="developer-role">负责人</span>
            </div>
            <span v-if="!member.owner" class="developer-row-meta">{{ permissionText(member.permissions) }}</span>
          </div>
          <div v-if="!member.owner" class="developer-row-actions">
            <Button variant="ghost" @click="start({ kind: 'permissions', member }, $event)">调整权限</Button>
            <Button variant="ghost" @click="start({ kind: 'transfer', member }, $event)">发起交接</Button>
            <Button variant="ghost" @click="start({ kind: 'remove', member }, $event)">移除</Button>
          </div>
        </li>
      </ul>
    </DeveloperListState>
  </section>
  <section class="developer-section" aria-labelledby="mall-invitations-title">
    <div class="developer-section-heading"><h2 id="mall-invitations-title">已发邀请</h2></div>
    <DeveloperListState :count="invitations.rows.value.length" :loading="invitations.loading.value" :error="invitations.error.value"
      :after="invitations.after.value" empty="暂无邀请。" @refresh="invitations.load()" @more="invitations.load(true)">
      <ul class="developer-rows">
        <li v-for="invitation in invitations.rows.value" :key="invitation.id" class="developer-row">
          <div>
            <strong class="developer-row-title">{{ invitation.email }}</strong>
            <span class="developer-row-meta">{{ invitationLabels[invitation.status] }} ·
              <time :datetime="invitation.expiresAt">{{ formatWorkflowTime(invitation.expiresAt) }}</time> 到期
            </span>
            <span class="developer-row-meta">{{ permissionText(invitation.permissions) }}</span>
          </div>
          <div v-if="invitation.status === 'PENDING'" class="developer-row-actions">
            <Button variant="ghost" @click="start({ kind: 'revoke', id: invitation.id }, $event)">撤回邀请</Button>
          </div>
        </li>
      </ul>
    </DeveloperListState>
  </section>
  <section class="developer-section" aria-labelledby="mall-transfers-title">
    <div class="developer-section-heading"><h2 id="mall-transfers-title">负责人交接记录</h2></div>
    <DeveloperListState :count="transfers.rows.value.length" :loading="transfers.loading.value" :error="transfers.error.value"
      :after="transfers.after.value" empty="暂无交接记录。" @refresh="transfers.load()" @more="transfers.load(true)">
      <ul class="developer-rows">
        <li v-for="transfer in transfers.rows.value" :key="transfer.id" class="developer-row">
          <div>
            <strong class="developer-row-title">{{ transfer.type === 'RECOVERY' ? '申诉交接' : '正常交接' }} · {{ transferLabels[transfer.status] }}</strong>
            <span class="developer-row-meta">接任账号 {{ transfer.toAccountId }} ·
              <time :datetime="transfer.createdAt">{{ formatWorkflowTime(transfer.createdAt) }}</time>
            </span>
          </div>
          <div v-if="transfer.type === 'NORMAL' && transfer.status === 'AWAITING_ACCEPTANCE'" class="developer-row-actions">
            <Button variant="ghost" @click="start({ kind: 'cancel', id: transfer.id }, $event)">撤销交接</Button>
          </div>
        </li>
      </ul>
    </DeveloperListState>
  </section>
  <ConfigDialog v-if="action && dialog" :title="dialog.title" :description="dialog.description" :busy="busy" @close="close">
    <form class="developer-dialog-form" @submit.prevent="submit">
      <p v-if="memberName" class="developer-row-title">{{ memberName }}</p>
      <label v-if="action.kind === 'invite'" class="field-label">受邀邮箱
        <input v-model="email" class="field-input" type="email" maxlength="254" autocomplete="off" required :disabled="busy" />
      </label>
      <PermissionFields v-if="action.kind === 'invite' || action.kind === 'permissions'" v-model="permissionDraft" :disabled="busy" />
      <p v-if="actionError" role="alert" class="form-error">{{ actionError }}</p>
      <div class="developer-dialog-actions">
        <Button variant="secondary" :disabled="busy" @click="close">取消</Button>
        <Button type="submit" :variant="action.kind === 'remove' ? 'danger' : 'primary'" :disabled="busy">{{ busy ? '正在提交…' : dialog.title }}</Button>
      </div>
    </form>
  </ConfigDialog>
</template>
