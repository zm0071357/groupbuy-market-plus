<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, shallowRef, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  DropdownMenuContent, DropdownMenuItem, DropdownMenuPortal, DropdownMenuRoot,
  DropdownMenuSeparator, DropdownMenuTrigger,
} from 'reka-ui'
import { ArrowLeft, ArrowRight, CircleAlert, Ellipsis, KeyRound, LoaderCircle, Pencil, Plus, Power, RefreshCw, Settings, Store } from 'lucide-vue-next'
import { CONFIG_PERMISSIONS, OpsApiError, opsApi, type MallConfig } from '../api/ops'
import MallConfigDialog from '../components/config/MallConfigDialog.vue'
import type { MallAction } from '../components/config/mall-actions'
import Button from '../components/ui/Button.vue'
import { useSessionStore } from '../stores/session'
import { isInternalPlatform } from '../platform'

const title = isInternalPlatform ? '体系内商城' : '已接入商城'
const pageSize = 10
const session = useSessionStore()
const router = useRouter()
const malls = ref<MallConfig[]>([])
const cursors = ref([''])
const loading = ref(true)
const loaded = ref(false)
const hasNext = ref(false)
const listError = ref('')
const success = ref('')
const action = shallowRef<MallAction | null>(null)
const pageTitle = ref<HTMLHeadingElement | null>(null)
let request: AbortController | undefined
let returnFocus: HTMLElement | null = null

const canList = computed(() => session.hasPermission(CONFIG_PERMISSIONS.mallList))
const canEdit = computed(() => session.hasPermission(CONFIG_PERMISSIONS.mallUpdate))
const canRegister = computed(() => session.hasPermission(CONFIG_PERMISSIONS.mallRegister))
const canEnable = computed(() => session.hasPermission(CONFIG_PERMISSIONS.mallEnable))
const canRotate = computed(() => session.hasPermission(CONFIG_PERMISSIONS.mallRotateCredential))
const hasActions = computed(() => canEdit.value || canEnable.value || canRotate.value)

async function loadPage(history = cursors.value) {
  if (!canList.value) {
    loading.value = false
    return
  }
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  listError.value = ''

  try {
    const result = await opsApi.listMalls(history.at(-1) ?? '', pageSize + 1, current.signal)
    if (current.signal.aborted) return
    malls.value = result.slice(0, pageSize)
    hasNext.value = result.length > pageSize
    cursors.value = history
    loaded.value = true
  } catch (failure) {
    if (current.signal.aborted) return
    if (failure instanceof OpsApiError && (failure.status === 401 || failure.status === 403)) {
      malls.value = []
      loaded.value = false
      hasNext.value = false
    }
    listError.value = failure instanceof OpsApiError ? failure.message : '加载商城列表失败，请重试。'
  } finally {
    if (request === current) loading.value = false
  }
}

function goNext() {
  const last = malls.value.at(-1)
  if (!loading.value && hasNext.value && last) void loadPage([...cursors.value, last.mallId])
}

function goPrevious() {
  if (!loading.value && cursors.value.length > 1) void loadPage(cursors.value.slice(0, -1))
}

function openRegistration(event: MouseEvent) {
  returnFocus = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  success.value = ''
  action.value = { kind: 'register' }
}

function openAction(kind: 'edit' | 'enabled' | 'rotate', mall: MallConfig) {
  returnFocus = document.getElementById(`mall-actions-${mall.mallId}`)
  success.value = ''
  action.value = { kind, mall }
}

function closeAction() {
  action.value = null
  const target = returnFocus
  returnFocus = null
  void nextTick(() => {
    if (target?.isConnected && !target.matches(':disabled')) target.focus()
    else pageTitle.value?.focus()
  })
}

function applyChange(message: string) {
  success.value = message
  void loadPage()
}

function reconcile() {
  closeAction()
  void loadPage()
}

onMounted(() => void loadPage())
onUnmounted(() => request?.abort())
watch(canList, (allowed) => {
  if (allowed) void loadPage([''])
  else {
    request?.abort()
    malls.value = []
    loaded.value = false
    loading.value = false
    hasNext.value = false
    action.value = null
  }
})
</script>

<template>
  <section class="mall-view" aria-labelledby="mall-heading">
    <header class="mall-heading">
      <div>
        <h1 id="mall-heading" ref="pageTitle" tabindex="-1">{{ title }}</h1>
      </div>
      <div v-if="canList" class="heading-actions">
        <Button variant="secondary" :disabled="loading" @click="loadPage()">
          <RefreshCw :size="15" :class="{ spinner: loading }" aria-hidden="true" /> 刷新
        </Button>
        <Button v-if="canRegister" :disabled="loading" @click="openRegistration">
          <Plus :size="17" aria-hidden="true" /> 登记商城
        </Button>
      </div>
    </header>

    <p v-if="success" class="mall-success" role="status">{{ success }}</p>
    <div v-if="!canList" class="mall-state mall-panel">
      <CircleAlert :size="22" aria-hidden="true" />
      <p>当前账号无权查看商城</p>
    </div>
    <div v-else class="mall-panel" :aria-busy="loading">
      <div v-if="listError && loaded" class="mall-notice form-error" role="alert">
        <span>{{ listError }}</span>
        <Button variant="secondary" :disabled="loading" @click="loadPage()">重试</Button>
      </div>
      <div v-if="!loaded && loading" class="mall-state" role="status">
        <LoaderCircle :size="21" class="spinner" aria-hidden="true" />
        <p>正在加载商城</p>
      </div>
      <div v-else-if="!loaded && listError" class="mall-state">
        <CircleAlert :size="22" aria-hidden="true" />
        <p>无法加载商城列表</p>
        <span role="alert">{{ listError }}</span>
        <Button variant="secondary" @click="loadPage()">重试</Button>
      </div>
      <template v-else-if="loaded">
        <table v-if="malls.length" class="mall-table">
          <caption class="sr-only">{{ title }}</caption>
          <colgroup><col /><col class="mall-status-col" /><col v-if="hasActions" class="mall-action-col" /></colgroup>
          <thead>
            <tr><th scope="col">商城</th><th scope="col">接入状态</th>
              <th v-if="hasActions" scope="col" class="mall-operation">操作</th></tr>
          </thead>
          <tbody>
            <tr v-for="mall in malls" :key="mall.mallId">
              <th scope="row">
                <span class="mall-name" :title="mall.name">{{ mall.name }}</span>
                <code class="mall-id technical-id">{{ mall.mallId }}</code>
                <template v-if="isInternalPlatform">
                  <span class="mall-detail">负责人：{{ mall.ownerDisplayName || (mall.ownerAccountId ? `账号 #${mall.ownerAccountId}` : '未绑定') }}</span>
                  <details v-if="mall.notifyType === 'MQ' && mall.mqExchange && mall.mqRoutingKey" class="mall-detail mall-mq">
                    <summary>MQ 通知</summary>
                    <dl>
                      <div><dt>交换机</dt><dd><code class="technical-id">{{ mall.mqExchange }}</code></dd></div>
                      <div><dt>订阅绑定键</dt><dd><code class="technical-id">{{ mall.mqRoutingKey }}</code></dd></div>
                    </dl>
                  </details>
                  <span v-else class="mall-detail">
                    {{ mall.notifyType === 'MQ' ? 'MQ 通知' : mall.callbackUrl ? 'HTTPS 通知' : '通知未配置' }}
                  </span>
                </template>
              </th>
              <td>
                <span class="mall-status" :class="{ 'mall-status-enabled': mall.enabled }">
                  <span class="status-dot" aria-hidden="true"></span>{{ mall.enabled ? '启用' : '停用' }}
                </span>
              </td>
              <td v-if="hasActions" class="mall-operation">
                <DropdownMenuRoot>
                  <DropdownMenuTrigger as-child>
                    <button
                      :id="`mall-actions-${mall.mallId}`" type="button" class="icon-button"
                      :disabled="loading" :aria-label="`商城 ${mall.mallId} 的操作`"
                    >
                      <Ellipsis :size="19" aria-hidden="true" />
                    </button>
                  </DropdownMenuTrigger>
                  <DropdownMenuPortal>
                    <DropdownMenuContent class="mall-menu" align="end" :side-offset="5" @close-auto-focus="event => action && event.preventDefault()">
                      <DropdownMenuItem v-if="isInternalPlatform && canEdit" class="mall-menu-item"
                        @select="router.push({ name: 'mall-notification', params: { mallId: mall.mallId } })">
                        <Settings :size="15" aria-hidden="true" /> 接入配置
                      </DropdownMenuItem>
                      <DropdownMenuItem v-if="canEdit" class="mall-menu-item" @select="openAction('edit', mall)">
                        <Pencil :size="15" aria-hidden="true" /> 修改名称
                      </DropdownMenuItem>
                      <DropdownMenuSeparator v-if="canEdit && (canEnable || canRotate)" class="mall-menu-separator" />
                      <DropdownMenuItem v-if="canEnable" class="mall-menu-item" :class="{ destructive: mall.enabled }" @select="openAction('enabled', mall)">
                        <Power :size="15" aria-hidden="true" /> {{ mall.enabled ? '停用商城' : '启用商城' }}
                      </DropdownMenuItem>
                      <DropdownMenuItem v-if="canRotate" class="mall-menu-item" @select="openAction('rotate', mall)">
                        <KeyRound :size="15" aria-hidden="true" /> 轮换凭证
                      </DropdownMenuItem>
                    </DropdownMenuContent>
                  </DropdownMenuPortal>
                </DropdownMenuRoot>
              </td>
            </tr>
          </tbody>
        </table>
        <div v-else class="mall-state">
          <Store :size="22" aria-hidden="true" />
          <p>{{ cursors.length > 1 ? '此页没有商城' : '暂无商城' }}</p>
          <span v-if="cursors.length === 1 && canRegister">登记商城后即可维护接入配置。</span>
        </div>
        <footer v-if="malls.length || cursors.length > 1" class="mall-pagination">
          <p>第 {{ cursors.length }} 页 · 本页 {{ malls.length }} 家商城</p>
          <nav v-if="hasNext || cursors.length > 1" aria-label="商城列表分页">
            <Button variant="secondary" :disabled="loading || cursors.length === 1" @click="goPrevious">
              <ArrowLeft :size="14" aria-hidden="true" /> 上一页
            </Button>
            <Button variant="secondary" :disabled="loading || !hasNext" @click="goNext">
              下一页 <ArrowRight :size="14" aria-hidden="true" />
            </Button>
          </nav>
        </footer>
      </template>
    </div>

    <MallConfigDialog v-if="action" :action="action" @close="closeAction" @changed="applyChange" @reconcile="reconcile" />
  </section>
</template>

<style scoped>
.mall-view { max-width: 84rem; margin-inline: auto; padding: clamp(1.125rem, 3.3vw, 2.75rem); }
.mall-heading { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 1rem; margin-bottom: 1.5rem; }
.mall-heading h1 { margin: 0; font-size: 24px; font-weight: 680; letter-spacing: -.02em; line-height: 1.3; }
.mall-heading p { margin: .375rem 0 0; color: var(--muted-foreground); line-height: 1.5; }
.heading-actions, .mall-pagination nav { display: flex; flex-wrap: wrap; gap: .5rem; }
.mall-panel { min-width: 0; border: 1px solid var(--border); border-radius: .75rem; background: var(--sheet); }
.mall-state { display: grid; min-height: 12rem; align-content: center; justify-items: center; gap: .5rem; padding: 1.25rem; text-align: center; color: var(--muted-foreground); }
.mall-state p { margin: 0; color: var(--foreground); font-weight: 600; }
.mall-state span { overflow-wrap: anywhere; }
.mall-state .button { margin-top: .5rem; }
.mall-success, .mall-notice { margin: 0 0 1rem; }
.mall-success { color: var(--positive); overflow-wrap: anywhere; }
.mall-notice { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; margin: 1rem; }
.mall-table { width: 100%; table-layout: fixed; border-collapse: collapse; text-align: start; }
.mall-status-col { width: 7rem; }
.mall-action-col { width: 4.5rem; }
.mall-table th, .mall-table td { min-width: 0; padding: .625rem .95rem; text-align: start; vertical-align: middle; }
.mall-table thead th { color: var(--muted-foreground); font-size: .875rem; font-weight: 550; }
.mall-table tbody :is(th, td) { border-top: 1px solid var(--rule); }
.mall-table tbody tr:hover { background: var(--muted); }
.mall-name, .mall-id { display: block; }
.mall-name { overflow-wrap: anywhere; font-weight: 600; }
.mall-id { color: var(--muted-foreground); font-size: .875rem; }
.mall-id { overflow-wrap: anywhere; }
.mall-detail { display: block; margin-top: .25rem; color: var(--muted-foreground); font-size: .8125rem; overflow-wrap: anywhere; }
.mall-mq summary { width: fit-content; cursor: pointer; }
.mall-mq dl { display: grid; gap: .25rem; margin: .25rem 0 0; padding-left: .75rem; }
.mall-mq dl div { display: grid; grid-template-columns: 4.5rem minmax(0, 1fr); gap: .5rem; }
.mall-mq dd { margin: 0; }
.mall-status { display: inline-flex; align-items: center; gap: .375rem; white-space: nowrap; color: var(--muted-foreground); }
.mall-status-enabled { color: var(--positive); }
.status-dot { width: .375rem; height: .375rem; border: 1px solid currentColor; border-radius: 50%; }
.mall-status-enabled .status-dot { background: currentColor; }
.mall-operation { text-align: end !important; }
.mall-menu { min-width: 9rem; border-radius: .5rem; padding: .25rem; background: var(--sheet); box-shadow: 0 4px 14px rgb(24 38 33 / 16%); }
.mall-menu-item { display: flex; align-items: center; gap: .5rem; min-height: 2.25rem; padding: .375rem .5rem; border-radius: .375rem; cursor: pointer; }
.mall-menu-item[data-highlighted] { background: var(--muted); outline: none; }
.mall-menu-item.destructive { color: var(--danger); }
.mall-menu-separator { margin: .25rem 0; border-top: 1px solid var(--rule); }
.mall-pagination { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .75rem; border-top: 1px solid var(--rule); padding: .75rem .95rem; }
.mall-pagination p { margin: 0; color: var(--muted-foreground); font-variant-numeric: tabular-nums; }
@media (max-width: 650px) {
  .mall-table, .mall-table tbody { display: block; }
  .mall-table colgroup, .mall-table thead { display: none; }
  .mall-table tbody tr { display: grid; grid-template-columns: minmax(0, 1fr) auto auto; gap: .25rem .5rem; align-items: center; padding: .75rem .875rem; }
  .mall-table tbody tr + tr { border-top: 1px solid var(--rule); }
  .mall-table tbody :is(th, td) { border: 0; padding: 0; }
  .mall-table tbody th { grid-column: 1; grid-row: 1; }
  .mall-table tbody td:nth-child(2) { grid-column: 2; grid-row: 1; }
  .mall-table tbody td:nth-child(3) { grid-column: 3; grid-row: 1; }
}
</style>
