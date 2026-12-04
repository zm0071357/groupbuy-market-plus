<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import {
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuPortal,
  DropdownMenuRoot,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from 'reka-ui'
import {
  ArrowLeft,
  ArrowRight,
  CircleAlert,
  Ellipsis,
  KeyRound,
  LoaderCircle,
  Plus,
  Power,
  RefreshCw,
  Shield,
  UsersRound,
} from 'lucide-vue-next'
import { OpsApiError, ROLE_LABELS, USER_PERMISSIONS, opsApi, type UserAccount } from '../api/ops'
import UserManagementDialog from '../components/users/UserManagementDialog.vue'
import Button from '../components/ui/Button.vue'
import type { UserAction, UserChange } from '../components/users/actions'
import { useSessionStore } from '../stores/session'

const pageSize = 10
const session = useSessionStore()
const users = ref<UserAccount[]>([])
const cursors = ref([0])
const loaded = ref(false)
const loading = ref(true)
const hasNext = ref(false)
const listError = ref('')
const success = ref('')
const action = shallowRef<UserAction | null>(null)
let listRequest: AbortController | undefined
let returnFocus: HTMLElement | null = null

const canList = computed(() => session.hasPermission(USER_PERMISSIONS.list))
const canAssign = computed(
  () => session.hasPermission(USER_PERMISSIONS.assignRoles) && session.hasPermission(USER_PERMISSIONS.listRoles),
)
const canCreate = computed(() => canAssign.value && session.hasPermission(USER_PERMISSIONS.create))
const canReset = computed(() => session.hasPermission(USER_PERMISSIONS.resetPassword))
const canEnable = computed(() => session.hasPermission(USER_PERMISSIONS.enable))
const hasActions = computed(() => canAssign.value || canReset.value || canEnable.value)

async function loadPage(history = cursors.value) {
  if (!canList.value) {
    loading.value = false
    return
  }
  listRequest?.abort()
  const request = new AbortController()
  listRequest = request
  loading.value = true
  listError.value = ''

  try {
    const result = await opsApi.listUsers(history.at(-1) ?? 0, pageSize + 1, request.signal)
    if (request.signal.aborted) return

    users.value = result.slice(0, pageSize)
    hasNext.value = result.length > pageSize
    cursors.value = history
    loaded.value = true
  } catch (failure) {
    if (request.signal.aborted) return
    if (failure instanceof OpsApiError) {
      if (failure.status === 403) {
        users.value = []
        loaded.value = false
        hasNext.value = false
      }
      listError.value = failure.message
    } else {
      listError.value = '加载用户列表失败，请重试。'
    }
  } finally {
    if (listRequest === request) loading.value = false
  }
}

function goNext() {
  const lastUser = users.value.at(-1)
  if (!loading.value && hasNext.value && lastUser) {
    void loadPage([...cursors.value, lastUser.id])
  }
}

function goPrevious() {
  if (!loading.value && cursors.value.length > 1) {
    void loadPage(cursors.value.slice(0, -1))
  }
}

function menuId(user: UserAccount) {
  return `user-actions-${user.id}`
}

function openCreate(event: MouseEvent) {
  returnFocus = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  success.value = ''
  action.value = { kind: 'create' }
}

function openUserAction(kind: 'roles' | 'password' | 'enabled', user: UserAccount) {
  returnFocus = document.getElementById(menuId(user))
  success.value = ''
  action.value = { kind, user }
}

function closeAction() {
  action.value = null
  const target = returnFocus
  returnFocus = null
  if (target) void nextTick(() => target.focus())
}

async function applyChange(change: UserChange) {
  closeAction()
  const name = change.user.displayName
  switch (change.kind) {
    case 'create':
      success.value = `已创建「${name}」账号。`
      void loadPage()
      break
    case 'roles':
      success.value = `已更新「${name}」的角色。`
      users.value = users.value.map((user) => user.id === change.user.id ? { ...user, roles: change.roles } : user)
      break
    case 'password':
      success.value = `已重置「${name}」的密码。`
      break
    case 'enabled':
      success.value = `已${change.enabled ? '启用' : '停用'}「${name}」账号。`
      users.value = users.value.map((user) => user.id === change.user.id ? { ...user, enabled: change.enabled } : user)
      break
  }

  if (change.kind !== 'create' && change.user.id === session.user?.id) {
    try {
      // 修改自己的账号后，确认当前会话是否仍然有效。
      await session.refresh()
    } catch {
      listError.value = '账号已更新，暂时无法确认当前会话。'
    }
  }
}

onMounted(() => void loadPage())
onUnmounted(() => listRequest?.abort())
watch(canList, (allowed) => {
  if (allowed) {
    void loadPage([0])
  } else {
    listRequest?.abort()
    users.value = []
    loaded.value = false
    loading.value = false
    hasNext.value = false
    action.value = null
  }
})
</script>

<template>
  <section class="users-view" aria-labelledby="users-title">
    <header class="users-heading">
      <div>
        <h1 id="users-title">用户管理</h1>
        <p>管理运营后台账号和角色。</p>
      </div>

      <div v-if="canList" class="heading-actions">
        <Button variant="secondary" :disabled="loading" @click="loadPage()">
          <RefreshCw :size="15" :class="{ 'spin': loading }" aria-hidden="true" />
          刷新
        </Button>
        <Button v-if="canCreate" :disabled="loading" @click="openCreate">
          <Plus :size="17" aria-hidden="true" />
          新建用户
        </Button>
      </div>
    </header>

    <p v-if="success" class="status-message" role="status">{{ success }}</p>

    <div v-if="!canList" class="users-state users-panel">
      <Shield :size="22" aria-hidden="true" />
      <p class="state-title">当前账号无权查看用户</p>
      <p class="state-meta">请联系超级管理员分配权限。</p>
    </div>

    <div v-else class="users-panel" :aria-busy="loading">
      <div v-if="listError && loaded" class="list-notice" role="alert">
        <CircleAlert :size="16" aria-hidden="true" />
        <span>{{ listError }}</span>
        <button type="button" class="button button-secondary" :disabled="loading" @click="loadPage()">重试</button>
      </div>

      <div v-if="!loaded && loading" class="users-state" role="status">
        <LoaderCircle :size="21" class="spin" aria-hidden="true" />
        <p class="state-title">正在加载用户</p>
      </div>
      <div v-else-if="!loaded && listError" class="users-state">
        <CircleAlert :size="22" aria-hidden="true" />
        <p class="state-title">无法加载用户列表</p>
        <p class="state-meta" role="alert">{{ listError }}</p>
        <button type="button" class="button button-secondary state-button" @click="loadPage()">重试</button>
      </div>

      <template v-else-if="loaded">
        <table v-if="users.length" class="users-table">
          <caption class="sr-only">内部运营账号与角色</caption>
          <colgroup>
            <col class="col-account" />
            <col class="col-role" />
            <col class="col-state" />
            <col v-if="hasActions" class="col-operations" />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">账号</th>
              <th scope="col">角色</th>
              <th scope="col">状态</th>
              <th v-if="hasActions" scope="col" class="operation-cell">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in users" :key="user.id">
              <th scope="row">
                <div class="account-cell">
                  <span class="account-avatar" :data-tone="user.id % 4" aria-hidden="true">
                    {{ Array.from(user.displayName || user.username)[0]?.toUpperCase() }}
                  </span>
                  <div class="account-identity">
                    <span class="account-name" :title="user.displayName">{{ user.displayName }}</span>
                    <span class="account-login" :title="user.username">{{ user.username }}</span>
                  </div>
                </div>
              </th>
              <td>
                <div v-if="user.roles.length" class="role-list">
                  <span v-for="role in user.roles" :key="role" class="role-chip">{{ ROLE_LABELS[role] ?? role }}</span>
                </div>
                <span v-else class="state-meta">未分配</span>
              </td>
              <td>
                <span class="account-status" :class="{ 'account-status-enabled': user.enabled }">
                  <span class="status-dot" aria-hidden="true"></span>
                  {{ user.enabled ? '启用' : '停用' }}
                </span>
              </td>
              <td v-if="hasActions" class="operation-cell">
                <DropdownMenuRoot>
                  <DropdownMenuTrigger as-child>
                    <button
                      :id="menuId(user)"
                      type="button"
                      class="row-action"
                      :disabled="loading"
                      :aria-label="`账号 ${user.username} 的操作`"
                    >
                      <Ellipsis :size="19" aria-hidden="true" />
                    </button>
                  </DropdownMenuTrigger>
                  <DropdownMenuPortal>
                    <DropdownMenuContent
                      class="user-menu"
                      align="end"
                      :side-offset="5"
                      @close-auto-focus="(event) => action && event.preventDefault()"
                    >
                      <DropdownMenuItem v-if="canAssign" class="user-menu-item" @select="openUserAction('roles', user)">
                        <Shield :size="15" aria-hidden="true" />
                        分配角色
                      </DropdownMenuItem>
                      <DropdownMenuItem v-if="canReset" class="user-menu-item" @select="openUserAction('password', user)">
                        <KeyRound :size="15" aria-hidden="true" />
                        重置密码
                      </DropdownMenuItem>
                      <DropdownMenuSeparator v-if="canEnable && (canAssign || canReset)" class="user-menu-divider" />
                      <DropdownMenuItem
                        v-if="canEnable"
                        class="user-menu-item"
                        :class="{ 'menu-destructive': user.enabled }"
                        @select="openUserAction('enabled', user)"
                      >
                        <Power :size="15" aria-hidden="true" />
                        {{ user.enabled ? '停用账号' : '启用账号' }}
                      </DropdownMenuItem>
                    </DropdownMenuContent>
                  </DropdownMenuPortal>
                </DropdownMenuRoot>
              </td>
            </tr>
          </tbody>
        </table>

        <div v-else class="users-state">
          <UsersRound :size="22" aria-hidden="true" />
          <p class="state-title">{{ cursors.length > 1 ? '此页没有用户' : '暂无用户' }}</p>
          <p v-if="cursors.length === 1 && canCreate" class="state-meta">可通过「新建用户」添加运营账号。</p>
        </div>

        <footer v-if="users.length || cursors.length > 1" class="users-pagination">
          <p>第 <span>{{ cursors.length }}</span> 页 · 本页 <span>{{ users.length }}</span> 位用户</p>
          <nav v-if="hasNext || cursors.length > 1" aria-label="用户列表分页">
            <button
              class="button button-secondary page-button"
              type="button"
              :disabled="loading || cursors.length === 1"
              @click="goPrevious"
            >
              <ArrowLeft :size="14" aria-hidden="true" /> 上一页
            </button>
            <button
              class="button button-secondary page-button"
              type="button"
              :disabled="loading || !hasNext"
              @click="goNext"
            >
              下一页 <ArrowRight :size="14" aria-hidden="true" />
            </button>
          </nav>
        </footer>
      </template>
    </div>

    <UserManagementDialog v-if="action" :action="action" @close="closeAction" @saved="applyChange" />
  </section>
</template>

<style scoped>
.users-view {
  padding: clamp(1.125rem, 3.3vw, 2.75rem);
  max-width: 84rem;
  margin-inline: auto;
}

.users-heading,
.heading-actions,
.users-pagination,
.users-pagination nav {
  display: flex;
  align-items: center;
}

.users-heading {
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 1rem;
  margin-bottom: 1.5rem;
}

.users-heading h1 {
  margin: 0;
  color: var(--foreground, #182621);
  font-size: 24px;
  font-weight: 680;
  letter-spacing: -0.02em;
  line-height: 1.3;
}

.users-heading p {
  margin: 0.375rem 0 0;
  color: var(--muted-foreground, #52605a);
  font-size: 14px;
  line-height: 1.5;
}

.heading-actions,
.users-pagination nav {
  gap: 0.5rem;
}

.users-panel {
  overflow: hidden;
  border: 1px solid var(--border, #e0e6e2);
  border-radius: 0.75rem;
  background: var(--sheet, #fff);
}

.users-table {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  text-align: left;
}

.col-role { width: 33%; }
.col-state { width: 16%; }
.col-operations { width: 5rem; }

.users-table thead th {
  padding: 0.75rem 1.125rem;
  color: var(--muted-foreground, #52605a);
  font-size: 0.75rem;
  font-weight: 550;
  white-space: nowrap;
}

.users-table tbody :is(th, td) {
  padding: 0.6875rem 1.125rem;
  border-top: 1px solid var(--border, #e0e6e2);
  vertical-align: middle;
  text-align: left;
}

.users-table tbody tr:hover {
  background: var(--row-hover, #f7faf8);
}

.account-cell {
  display: flex;
  gap: 0.6875rem;
  align-items: center;
  min-height: 2rem;
}

.account-avatar {
  width: 2rem;
  height: 2rem;
  flex: 0 0 2rem;
  display: grid;
  place-items: center;
  color: #31514a;
  background: #e8f1ee;
  border-radius: 50%;
  font-size: 0.8125rem;
  font-weight: 650;
}

.account-avatar[data-tone='1'] { color: #3f5262; background: #e8eef2; }
.account-avatar[data-tone='2'] { color: #5d523a; background: #f1eee5; }
.account-avatar[data-tone='3'] { color: #5c484c; background: #f3eaeb; }

.account-identity {
  min-width: 0;
  display: grid;
  gap: 0.125rem;
}

.account-identity span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.account-name {
  color: var(--foreground, #182621);
  font-size: 14px;
  font-weight: 610;
}

.account-login {
  color: var(--muted-foreground, #52605a);
  font-size: 12px;
  font-weight: 400;
}

.role-list {
  display: flex;
  flex-wrap: wrap;
  gap: 0.3125rem;
}

.role-chip {
  padding: 0.125rem 0.4375rem;
  border: 1px solid var(--border, #e0e6e2);
  border-radius: 0.3125rem;
  font-size: 12px;
  color: var(--foreground, #182621);
  white-space: nowrap;
}

.account-status {
  display: inline-flex;
  align-items: center;
  gap: 0.375rem;
  color: var(--muted-foreground, #52605a);
  font-size: 13px;
  white-space: nowrap;
}

.account-status-enabled { color: #246046; }

.status-dot {
  width: 0.375rem;
  height: 0.375rem;
  border: 1px solid currentColor;
  border-radius: 50%;
}

.account-status-enabled .status-dot { background: currentColor; }

.users-table :is(th, td).operation-cell { text-align: right; }

.row-action {
  display: inline-grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  padding: 0;
  border: 0;
  border-radius: 0.375rem;
  cursor: pointer;
  color: var(--muted-foreground, #52605a);
  background: transparent;
}

.row-action:hover:enabled,
.row-action[data-state='open'] {
  color: var(--foreground, #182621);
  background: var(--muted, #edf3f0);
}

.row-action:disabled {
  opacity: 0.45;
  cursor: default;
}

.user-menu {
  z-index: 30;
  min-width: 8.75rem;
  padding: 0.25rem;
  border: 1px solid var(--border, #e0e6e2);
  border-radius: 0.5rem;
  background: var(--sheet, #fff);
  color: var(--foreground, #182621);
}

.user-menu-item {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  min-height: 2rem;
  padding: 0.375rem 0.5rem;
  border-radius: 0.25rem;
  font-size: 0.8125rem;
  cursor: pointer;
  outline: none;
}

.user-menu-item[data-highlighted] { background: var(--muted, #edf3f0); }
.menu-destructive { color: #9f3731; }
.user-menu-divider { height: 1px; margin: 0.25rem; background: var(--border, #e0e6e2); }

.users-pagination {
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 0.625rem;
  min-height: 3.5rem;
  padding: 0.625rem 1.125rem;
  border-top: 1px solid var(--border, #e0e6e2);
  color: var(--muted-foreground, #52605a);
  font-size: 0.75rem;
}

.users-pagination p { margin: 0; font-variant-numeric: tabular-nums; }
.page-button { min-height: 2rem; font-size: 0.75rem; }

.users-state {
  display: grid;
  justify-items: center;
  align-content: center;
  gap: 0.4375rem;
  min-height: 12rem;
  padding: 1.5rem;
  color: var(--muted-foreground, #52605a);
  text-align: center;
}

.state-title {
  margin: 0.125rem 0 0;
  color: var(--foreground, #182621);
  font-size: 0.9375rem;
  font-weight: 600;
}

.state-meta {
  margin: 0;
  color: var(--muted-foreground, #52605a);
  font-size: 0.8125rem;
}

.state-button { margin-top: 0.5rem; }

.status-message,
.list-notice {
  border: 1px solid var(--border, #e0e6e2);
  border-radius: 0.375rem;
  padding: 0.625rem 0.875rem;
  font-size: 0.8125rem;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.status-message {
  margin: 0 0 0.875rem;
  background: #eef6f0;
  color: #275843;
}

.list-notice {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.5rem;
  border-width: 0 0 1px;
  border-radius: 0;
  color: #963b32;
  background: #fff6f4;
}

.list-notice > span { flex: 1; }
.spin { animation: load-spin 900ms linear infinite; }
@keyframes load-spin { to { transform: rotate(360deg); } }

@media (max-width: 540px) {
  .users-heading { margin-bottom: 1.125rem; }
  .users-table thead th,
  .users-table tbody :is(th, td),
  .users-pagination { padding-inline: 0.5rem; }
  .users-table :is(th, td).operation-cell { padding-inline: 0.25rem; }
  .col-role { width: 30%; }
  .col-state { width: 17%; }
  .col-operations { width: 46px; }
  .account-avatar { display: none; }
  .role-chip { padding-inline: 0.25rem; }
  .row-action { width: 39px; height: 40px; }
  .user-menu-item { min-height: 40px; }
}

@media (prefers-reduced-motion: reduce) {
  .spin { animation: none; }
}
</style>
