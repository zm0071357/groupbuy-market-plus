<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  CheckboxIndicator,
  CheckboxRoot,
  DialogContent,
  DialogDescription,
  DialogOverlay,
  DialogPortal,
  DialogRoot,
  DialogTitle,
} from 'reka-ui'
import { Check, LoaderCircle, X } from 'lucide-vue-next'
import { opsApi, OpsApiError, type RoleCode, type RoleOption } from '../../api/ops'
import { validateDisplayName, validatePassword, validateUsername } from '../../api/validation'
import type { UserAction, UserChange } from './actions'

const props = defineProps<{ action: UserAction }>()
const emit = defineEmits<{
  close: []
  saved: [change: UserChange]
}>()

const form = reactive({
  username: '',
  displayName: '',
  password: '',
  roles: props.action.kind === 'roles' ? [...props.action.user.roles] : [] as RoleCode[],
})
const errors = reactive({ username: '', displayName: '', password: '', roles: '' })
const busy = ref(false)
const error = ref('')
const roles = ref<RoleOption[]>([])
const rolesLoading = ref(false)
const rolesError = ref('')
const needsRoles = computed(() => props.action.kind === 'create' || props.action.kind === 'roles')
const offersInternalDeveloper = computed(() => roles.value.some(role => role.code === 'INTERNAL_DEVELOPER'))
const title = computed(() => {
  switch (props.action.kind) {
    case 'create': return '新建用户'
    case 'roles': return '分配角色'
    case 'password': return '重置密码'
    case 'enabled': return props.action.user.enabled ? '停用账号' : '启用账号'
  }
})
const submitLabel = computed(() => {
  if (props.action.kind === 'create') return '创建用户'
  if (props.action.kind === 'roles') return '保存角色'
  return title.value
})
const description = computed(() => {
  const action = props.action
  if (action.kind === 'create') return '创建运营后台账号，并为其分配角色。'
  if (action.kind === 'roles') return `更新「${action.user.displayName}」的角色。保存后，该用户需要重新登录。`
  if (action.kind === 'password') return `为「${action.user.displayName}」设置新密码，已有登录会话将失效。`
  return action.user.enabled
    ? `停用「${action.user.displayName}」后，账号将无法登录，已有登录会话也会失效。`
    : `启用「${action.user.displayName}」后，该用户可以重新登录运营后台。`
})

function describeError(failure: unknown, fallback: string) {
  return failure instanceof OpsApiError ? failure.message : fallback
}

async function loadRoles() {
  rolesLoading.value = true
  rolesError.value = ''
  try {
    roles.value = await opsApi.listRoles()
    if (roles.value.length === 0) rolesError.value = '当前没有可分配的角色。'
  } catch (failure) {
    rolesError.value = describeError(failure, '加载角色失败，请重试。')
  } finally {
    rolesLoading.value = false
  }
}

onMounted(() => {
  if (needsRoles.value) void loadRoles()
})

function roleDisabled(code: RoleCode) {
  if (busy.value) return true
  if (form.roles.includes(code)) return false
  return code === 'INTERNAL_DEVELOPER' ? form.roles.length > 0 : form.roles.includes('INTERNAL_DEVELOPER')
}

function changeRole(code: RoleCode, checked: boolean | 'indeterminate') {
  if (checked === true && !form.roles.includes(code)) form.roles.push(code)
  if (checked !== true) form.roles = form.roles.filter((role) => role !== code)
  errors.roles = ''
}

function validate() {
  errors.username = props.action.kind === 'create' ? validateUsername(form.username) ?? '' : ''
  errors.displayName = props.action.kind === 'create' ? validateDisplayName(form.displayName) ?? '' : ''
  errors.password = props.action.kind === 'create' || props.action.kind === 'password'
    ? validatePassword(form.password) ?? ''
    : ''
  errors.roles = needsRoles.value && form.roles.length === 0 ? '请至少选择一个角色。' : ''
  if (needsRoles.value && form.roles.includes('INTERNAL_DEVELOPER') && form.roles.length > 1) {
    errors.roles = '内部开发者须单独分配。'
  }
  return !Object.values(errors).some(Boolean)
}

function requestClose() {
  if (!busy.value) emit('close')
}

async function submit() {
  if (busy.value || rolesLoading.value || rolesError.value) return
  error.value = ''
  if (!validate()) return

  busy.value = true
  try {
    const action = props.action
    switch (action.kind) {
      case 'create': {
        const user = await opsApi.createUser({
          username: form.username.trim().toLowerCase(),
          displayName: form.displayName.trim(),
          password: form.password,
          roles: [...form.roles],
        })
        emit('saved', { kind: 'create', user })
        break
      }
      case 'roles': {
        const selected = [...form.roles]
        await opsApi.assignUserRoles(action.user.id, selected)
        emit('saved', { kind: 'roles', user: action.user, roles: selected })
        break
      }
      case 'password':
        await opsApi.resetUserPassword(action.user.id, form.password)
        emit('saved', { kind: 'password', user: action.user })
        break
      case 'enabled': {
        const enabled = !action.user.enabled
        await opsApi.setUserEnabled(action.user.id, enabled)
        emit('saved', { kind: 'enabled', user: action.user, enabled })
        break
      }
    }
  } catch (failure) {
    error.value = describeError(failure, '保存失败，请重试。')
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <DialogRoot :open="true" @update:open="(open) => !open && requestClose()">
    <DialogPortal>
      <DialogOverlay class="user-dialog-overlay" />
      <DialogContent class="user-dialog" @interact-outside.prevent @close-auto-focus.prevent>
        <header class="user-dialog-heading">
          <div>
            <DialogTitle>{{ title }}</DialogTitle>
            <DialogDescription>{{ description }}</DialogDescription>
          </div>
          <button
            type="button"
            class="icon-button dialog-close"
            aria-label="关闭弹窗"
            :disabled="busy"
            @click="requestClose"
          >
            <X :size="19" aria-hidden="true" />
          </button>
        </header>

        <form class="user-dialog-form" :aria-busy="busy" novalidate @submit.prevent="submit">
          <div v-if="action.kind === 'create'" class="field-pair">
            <div class="input-field">
              <label for="user-create-username" class="field-label">登录名</label>
              <input
                id="user-create-username"
                v-model="form.username"
                class="field-input"
                name="username"
                maxlength="64"
                autocomplete="off"
                placeholder="如 zhangsan"
                :aria-invalid="Boolean(errors.username)"
                :disabled="busy"
                :aria-describedby="errors.username ? 'user-create-username-error' : undefined"
                @input="errors.username = ''"
              />
              <p v-if="errors.username" id="user-create-username-error" class="form-error" role="alert">
                {{ errors.username }}
              </p>
            </div>
            <div class="input-field">
              <label for="user-create-name" class="field-label">显示名称</label>
              <input
                id="user-create-name"
                v-model="form.displayName"
                class="field-input"
                name="displayName"
                maxlength="64"
                autocomplete="off"
                placeholder="填写姓名或工作称呼"
                :aria-invalid="Boolean(errors.displayName)"
                :disabled="busy"
                :aria-describedby="errors.displayName ? 'user-create-name-error' : undefined"
                @input="errors.displayName = ''"
              />
              <p v-if="errors.displayName" id="user-create-name-error" class="form-error" role="alert">
                {{ errors.displayName }}
              </p>
            </div>
          </div>

          <div v-if="action.kind === 'create' || action.kind === 'password'" class="input-field">
            <label for="user-management-password" class="field-label">{{ action.kind === 'create' ? '临时密码' : '新密码' }}</label>
            <input
              id="user-management-password"
              v-model="form.password"
              class="field-input"
              type="password"
              name="password"
              autocomplete="new-password"
              maxlength="72"
              :aria-invalid="Boolean(errors.password)"
              :disabled="busy"
              :aria-describedby="errors.password ? 'user-management-password-error' : 'user-management-password-hint'"
              @input="errors.password = ''"
            />
            <p v-if="errors.password" id="user-management-password-error" class="form-error" role="alert">
              {{ errors.password }}
            </p>
            <p v-else id="user-management-password-hint" class="field-hint">至少 6 个字符，最多 72 字节。</p>
          </div>

          <fieldset
            v-if="needsRoles" class="role-fieldset" :disabled="busy"
            :aria-describedby="offersInternalDeveloper ? 'internal-developer-role-hint' : undefined"
          >
            <legend class="field-label">角色</legend>
            <p v-if="rolesLoading" class="field-hint" role="status">正在加载角色…</p>
            <div v-else-if="rolesError" class="roles-retry">
              <p class="form-error" role="alert">{{ rolesError }}</p>
              <button type="button" class="button button-secondary" @click="loadRoles">重试</button>
            </div>
            <div v-else class="role-options">
              <div v-for="role in roles" :key="role.code" class="role-option">
                <CheckboxRoot
                  :id="`user-role-${role.code}`"
                  class="role-checkbox"
                  :model-value="form.roles.includes(role.code)"
                  :disabled="roleDisabled(role.code)"
                  @update:model-value="(checked) => changeRole(role.code, checked)"
                >
                  <CheckboxIndicator><Check :size="13" aria-hidden="true" /></CheckboxIndicator>
                </CheckboxRoot>
                <label :for="`user-role-${role.code}`">{{ role.label }}</label>
              </div>
            </div>
            <p v-if="errors.roles" class="form-error" role="alert">{{ errors.roles }}</p>
            <p v-if="offersInternalDeveloper" id="internal-developer-role-hint" class="field-hint internal-role-hint">
              内部开发者须单独分配。
            </p>
          </fieldset>

          <p v-if="error" class="form-error dialog-error" role="alert">{{ error }}</p>

          <footer class="user-dialog-actions">
            <button type="button" class="button button-secondary" :disabled="busy" @click="requestClose">取消</button>
            <button
              type="submit"
              class="button"
              :class="action.kind === 'enabled' && action.user.enabled ? 'button-danger' : 'button-primary'"
              :disabled="busy || rolesLoading || Boolean(rolesError)"
            >
              <LoaderCircle v-if="busy" :size="15" class="dialog-spinner" aria-hidden="true" />
              {{ busy ? '处理中…' : submitLabel }}
            </button>
          </footer>
        </form>
      </DialogContent>
    </DialogPortal>
  </DialogRoot>
</template>

<style scoped>
.user-dialog-overlay {
  position: fixed;
  z-index: 40;
  inset: 0;
  background: rgb(15 26 21 / 38%);
}

.user-dialog {
  position: fixed;
  z-index: 41;
  inset: 50% auto auto 50%;
  width: min(31rem, calc(100% - 2rem));
  max-height: calc(100dvh - 2rem);
  overflow: auto;
  overscroll-behavior: contain;
  padding: 1.5rem;
  transform: translate(-50%, -50%);
  background: var(--sheet, #fff);
  box-shadow: 0 12px 36px rgb(24 38 33 / 17%);
  border-radius: 0.875rem;
  color: var(--foreground, #182621);
}

.user-dialog-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 1rem;
  margin-bottom: 1.375rem;
}

.user-dialog-heading h2 {
  margin: 0;
  font-size: 1.25rem;
  font-weight: 650;
  line-height: 1.35;
}

.user-dialog-heading p,
.field-hint {
  margin: 0.375rem 0 0;
  font-size: 0.8125rem;
  color: var(--muted-foreground, #52605a);
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.dialog-close {
  flex: 0 0 auto;
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border: 0;
  border-radius: 0.375rem;
  background: transparent;
  color: var(--muted-foreground, #52605a);
  cursor: pointer;
}

.dialog-close:hover:enabled {
  background: var(--muted, #f0f3f1);
}

.user-dialog-form {
  display: grid;
  gap: 1rem;
}

.field-pair {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.875rem;
}

.input-field {
  display: grid;
  gap: 0.375rem;
}

.input-field :is(.field-hint, .form-error) {
  margin: 0;
}

.role-fieldset {
  min-inline-size: 0;
  padding: 0;
  margin: 0;
  border: 0;
}

.role-options,
.roles-retry {
  display: flex;
  flex-wrap: wrap;
  gap: 0.625rem 1.125rem;
  margin-block-start: 0.5rem;
  align-items: center;
}

.role-option {
  display: flex;
  align-items: center;
  min-height: 2rem;
  gap: 0.5rem;
  font-size: 0.875rem;
}

.role-checkbox {
  width: 1rem;
  height: 1rem;
  flex: 0 0 auto;
  display: grid;
  place-items: center;
  padding: 0;
  border-radius: 0.25rem;
  border: 1px solid var(--control-border, #96a39c);
  background: var(--sheet, #fff);
  cursor: pointer;
}

.role-checkbox span {
  display: grid;
  place-items: center;
}

.role-checkbox[data-state='checked'] {
  color: #fff;
  background: var(--primary);
  border-color: var(--primary);
}

.role-option > label { cursor: pointer; }
.role-checkbox:disabled + label { color: var(--muted-foreground); cursor: default; }
.internal-role-hint { margin-top: .375rem; }

.dialog-error {
  padding: 0.625rem 0.75rem;
  border: 1px solid #e9c8c4;
  border-radius: 0.375rem;
  background: #fff6f5;
  overflow-wrap: anywhere;
}

.user-dialog-actions {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 0.625rem;
  margin-top: 0.25rem;
}

.dialog-spinner {
  animation: dialog-spin 900ms linear infinite;
}

@keyframes dialog-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 480px) {
  .user-dialog {
    padding: 1.125rem;
  }

  .field-pair {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (prefers-reduced-motion: reduce) {
  .dialog-spinner { animation: none; }
}
</style>
