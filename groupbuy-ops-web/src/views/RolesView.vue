<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ArrowRight, CircleAlert, LoaderCircle, RefreshCw, ShieldCheck } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import { OpsApiError, USER_PERMISSIONS, opsApi, type RoleCode, type RoleOption } from '../api/ops'
import Button from '../components/ui/Button.vue'
import { useSessionStore } from '../stores/session'

const roleDescriptions: Record<RoleCode, string> = {
  SUPER_ADMIN: '拥有全量权限，可以管理内部账号和分配角色。',
  DEVELOPER: '面向技术配置人员，业务权限随模块上线开放。',
  OPERATOR: '面向日常运营人员，业务权限随模块上线开放。',
  INTERNAL_DEVELOPER: '通过内部平台维护本人负责的商城接入配置。',
}

const session = useSessionStore()
const roles = ref<RoleOption[]>([])
const loading = ref(true)
const error = ref('')
let controller: AbortController | undefined

const canAssign = computed(() => session.hasPermission(USER_PERMISSIONS.list)
  && session.hasPermission(USER_PERMISSIONS.assignRoles)
  && session.hasPermission(USER_PERMISSIONS.listRoles))

async function loadRoles() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  loading.value = true
  error.value = ''

  try {
    const result = await opsApi.listRoles(request.signal)
    if (!request.signal.aborted) roles.value = result
  } catch (failure) {
    if (request.signal.aborted) return
    roles.value = []
    error.value = failure instanceof OpsApiError ? failure.message : '加载角色列表失败，请重试。'
  } finally {
    if (controller === request) loading.value = false
  }
}

onMounted(() => void loadRoles())
onUnmounted(() => controller?.abort())
</script>

<template>
  <section class="roles-view" aria-labelledby="roles-title">
    <header class="roles-heading">
      <div>
        <h1 id="roles-title">角色管理</h1>
        <p>查看内置角色及其适用范围。</p>
      </div>
      <Button variant="secondary" :disabled="loading" @click="loadRoles">
        <RefreshCw :size="15" :class="{ spinner: loading }" aria-hidden="true" />
        刷新
      </Button>
    </header>

    <div class="roles-panel" :aria-busy="loading">
      <div v-if="loading" class="roles-state" role="status">
        <LoaderCircle :size="21" class="spinner" aria-hidden="true" />
        <p>正在加载角色</p>
      </div>
      <div v-else-if="error" class="roles-state">
        <CircleAlert :size="22" aria-hidden="true" />
        <p>无法加载角色列表</p>
        <span role="alert">{{ error }}</span>
        <Button variant="secondary" @click="loadRoles">重试</Button>
      </div>
      <div v-else-if="!roles.length" class="roles-state" role="status">
        <ShieldCheck :size="22" aria-hidden="true" />
        <p>暂无角色</p>
      </div>
      <table v-else class="roles-table">
        <caption class="sr-only">内部运营后台内置角色</caption>
        <colgroup>
          <col class="col-role-name" />
          <col class="col-role-code" />
          <col />
        </colgroup>
        <thead>
          <tr>
            <th scope="col">角色名称</th>
            <th scope="col">角色编码</th>
            <th scope="col">角色说明</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="role in roles" :key="role.code">
            <th scope="row">{{ role.label }}</th>
            <td><code class="technical-id">{{ role.code }}</code></td>
            <td>{{ roleDescriptions[role.code] ?? '适用范围以系统授权为准。' }}</td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="canAssign && roles.length" class="roles-help">
      <span>在用户管理中为指定账号分配角色。</span>
      <RouterLink :to="{ name: 'users' }" class="roles-link">
        前往用户管理 <ArrowRight :size="15" aria-hidden="true" />
      </RouterLink>
    </div>
  </section>
</template>

<style scoped>
.roles-view {
  max-width: 84rem;
  margin-inline: auto;
  padding: clamp(1.125rem, 3.3vw, 2.75rem);
}

.roles-heading {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  margin-bottom: 1.5rem;
}

.roles-heading h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 680;
  letter-spacing: -0.02em;
  line-height: 1.3;
}

.roles-heading p {
  margin: 0.375rem 0 0;
  color: var(--muted-foreground);
  line-height: 1.5;
}

.roles-panel {
  overflow: hidden;
  border: 1px solid var(--border);
  border-radius: 0.75rem;
  background: var(--sheet);
}

.roles-table {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  text-align: left;
}

.col-role-name { width: 23%; }
.col-role-code { width: 27%; }

.roles-table thead th {
  padding: 0.75rem 1.125rem;
  color: var(--muted-foreground);
  font-size: 0.75rem;
  font-weight: 550;
}

.roles-table tbody :is(th, td) {
  padding: 0.875rem 1.125rem;
  border-top: 1px solid var(--border);
  vertical-align: middle;
  text-align: left;
  overflow-wrap: anywhere;
}

.roles-table tbody th {
  font-weight: 610;
}

.roles-table tbody td {
  color: var(--muted-foreground);
  line-height: 1.5;
}

.roles-table code {
  color: var(--foreground);
  font-size: 0.8125rem;
}

.roles-state {
  display: grid;
  justify-items: center;
  align-content: center;
  gap: 0.5rem;
  min-height: 12rem;
  padding: 1.375rem;
  text-align: center;
  color: var(--muted-foreground);
}

.roles-state p {
  margin: 0;
  color: var(--foreground);
  font-weight: 600;
}

.roles-state > button { margin-top: 0.375rem; }
.roles-state > span { overflow-wrap: anywhere; }

.roles-help {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.375rem 1rem;
  margin-top: 1rem;
  color: var(--muted-foreground);
  font-size: 0.875rem;
  line-height: 1.6;
}

.roles-link {
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  color: var(--primary);
  font-weight: 550;
  text-decoration: underline;
}

@media (max-width: 540px) {
  .roles-table :is(thead th, tbody th, tbody td) { padding-inline: 0.5rem; }
  .col-role-name { width: 27%; }
  .col-role-code { width: 33%; }
  .roles-table tbody :is(th, td) { font-size: 0.875rem; }
}
</style>
