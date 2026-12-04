<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { CircleAlert, FolderTree, LoaderCircle, RefreshCw, Search, X } from 'lucide-vue-next'
import { OpsApiError, opsApi, type PermissionNode } from '../api/ops'
import PermissionTreeNode from '../components/permissions/PermissionTreeNode.vue'
import Button from '../components/ui/Button.vue'

const permissions = ref<PermissionNode[]>([])
const loaded = ref(false)
const loading = ref(true)
const loadError = ref('')
const search = ref('')
const searchInput = ref<HTMLInputElement | null>(null)
const query = computed(() => search.value.trim().toLowerCase())
const listExpanded = ref(new Set<string>())
const searchExpanded = ref(new Set<string>())
const expanded = computed(() => query.value ? searchExpanded.value : listExpanded.value)

let currentRequest: AbortController | undefined

function filterTree(nodes: PermissionNode[], keyword: string): PermissionNode[] {
  return nodes.flatMap((node) => {
    if (node.label.toLowerCase().includes(keyword) || node.code.toLowerCase().includes(keyword)) {
      return [node]
    }
    const children = filterTree(node.children, keyword)
    return children.length > 0 ? [{ ...node, children }] : []
  })
}

function branchCodes(nodes: PermissionNode[], onlyDirectories = false): string[] {
  return nodes.flatMap((node) => [
    ...(node.children.length && (!onlyDirectories || node.kind === 'DIRECTORY') ? [node.code] : []),
    ...branchCodes(node.children, onlyDirectories),
  ])
}

const filtered = computed(() => query.value ? filterTree(permissions.value, query.value) : permissions.value)

watch(filtered, (tree) => {
  if (query.value) searchExpanded.value = new Set(branchCodes(tree))
})

function toggleBranch(code: string) {
  const target = query.value ? searchExpanded : listExpanded
  const next = new Set(target.value)
  if (next.has(code)) next.delete(code)
  else next.add(code)
  target.value = next
}

function clearSearch() {
  search.value = ''
  searchInput.value?.focus()
}

async function loadPermissions() {
  currentRequest?.abort()
  const request = new AbortController()
  currentRequest = request
  loading.value = true
  loadError.value = ''
  try {
    const result = await opsApi.listPermissions(request.signal)
    if (request.signal.aborted) return

    if (!loaded.value) listExpanded.value = new Set(branchCodes(result, true))
    permissions.value = result
    loaded.value = true
  } catch (error) {
    if (request.signal.aborted) return
    if (error instanceof OpsApiError && (error.status === 401 || error.status === 403)) {
      permissions.value = []
      loaded.value = false
    }
    loadError.value = error instanceof OpsApiError ? error.message : '读取权限目录失败，请重试。'
  } finally {
    if (currentRequest === request) loading.value = false
  }
}

onMounted(() => void loadPermissions())
onUnmounted(() => currentRequest?.abort())
</script>

<template>
  <section class="permissions-view" aria-labelledby="permissions-title">
    <header class="permissions-heading">
      <div>
        <h1 id="permissions-title">权限管理</h1>
        <p>查看系统目录、菜单和操作对应的权限码。</p>
      </div>
      <Button variant="secondary" :disabled="loading" @click="loadPermissions">
        <RefreshCw :size="15" :class="{ spinner: loading }" aria-hidden="true" />
        刷新
      </Button>
    </header>

    <div class="permissions-panel" :aria-busy="loading">
      <div v-if="loadError && loaded" class="permission-notice form-error" role="alert">
        <CircleAlert :size="16" aria-hidden="true" />
        <span>{{ loadError }}</span>
        <Button variant="secondary" @click="loadPermissions">重试</Button>
      </div>

      <div v-if="!loaded && loading" class="permissions-state" role="status">
        <LoaderCircle :size="21" class="spinner" aria-hidden="true" />
        <p class="state-title">正在加载权限目录</p>
      </div>
      <div v-else-if="!loaded && loadError" class="permissions-state">
        <CircleAlert :size="22" aria-hidden="true" />
        <p class="state-title">无法加载权限目录</p>
        <p role="alert">{{ loadError }}</p>
        <Button variant="secondary" @click="loadPermissions">重试</Button>
      </div>
      <div v-else-if="!permissions.length" class="permissions-state">
        <FolderTree :size="22" aria-hidden="true" />
        <p class="state-title">暂无权限项</p>
      </div>
      <template v-else>
        <div class="permission-toolbar">
          <div class="permission-search">
            <Search :size="16" aria-hidden="true" />
            <input
              ref="searchInput"
              v-model="search"
              class="field-input"
              type="search"
              aria-label="搜索权限"
              placeholder="搜索名称或权限码"
            />
            <button
              v-if="search"
              type="button"
              aria-label="清除搜索"
              class="icon-button clear-search"
              @click="clearSearch"
            >
              <X :size="15" aria-hidden="true" />
            </button>
          </div>
        </div>

        <template v-if="filtered.length">
          <div class="permission-headings" aria-hidden="true">
            <span>权限项</span>
            <span>权限码</span>
            <span>类型</span>
          </div>
          <ul class="permission-list" aria-label="系统权限层级">
            <PermissionTreeNode
              v-for="permission in filtered"
              :key="permission.code"
              :node="permission"
              :expanded="expanded"
              :depth="0"
              @toggle="toggleBranch"
            />
          </ul>
        </template>
        <div v-else class="permissions-state" role="status">
          <Search :size="22" aria-hidden="true" />
          <p class="state-title">没有匹配的权限</p>
          <p>试试其他名称或权限码。</p>
        </div>
      </template>
    </div>
  </section>
</template>

<style scoped>
.permissions-view {
  max-width: 84rem;
  margin-inline: auto;
  padding: clamp(1.125rem, 3.3vw, 2.75rem);
}
.permissions-heading {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  margin-bottom: 1.5rem;
}
.permissions-heading h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 680;
  letter-spacing: -0.02em;
  line-height: 1.3;
}
.permissions-heading p {
  margin: 0.375rem 0 0;
  color: var(--muted-foreground);
  line-height: 1.5;
}
.permissions-panel {
  --permission-columns: minmax(0, 1.15fr) minmax(0, 1fr) 4.75rem;
  --permission-column-gap: 1rem;
  --permission-row-padding: 1.125rem;
  min-width: 0;
  border: 1px solid var(--border);
  border-radius: 0.75rem;
  background: var(--sheet);
}
.permission-toolbar {
  padding: 0.875rem var(--permission-row-padding);
}
.permission-search {
  position: relative;
  width: min(100%, 20rem);
}
.permission-search > svg {
  position: absolute;
  inset: 50% auto auto 0.75rem;
  transform: translateY(-50%);
  pointer-events: none;
  color: var(--muted-foreground);
}
.permission-search input {
  padding-inline: 2.125rem 2.5rem;
}
.permission-search input::-webkit-search-cancel-button { appearance: none; }
.clear-search {
  position: absolute;
  inset: 50% 0.125rem auto auto;
  transform: translateY(-50%);
}
.permission-headings {
  display: grid;
  grid-template-columns: var(--permission-columns);
  column-gap: var(--permission-column-gap);
  color: var(--muted-foreground);
  padding: 0.4375rem var(--permission-row-padding) 0.6875rem;
  font-size: 0.875rem;
}
.permission-list { margin: 0; padding: 0; list-style: none; }
.permissions-state {
  display: grid;
  min-height: 11rem;
  align-content: center;
  justify-items: center;
  gap: 0.5rem;
  padding: 1.5rem;
  color: var(--muted-foreground);
  text-align: center;
}
.permissions-state p { margin: 0; overflow-wrap: anywhere; }
.permissions-state .state-title { font-size: 0.9375rem; font-weight: 600; color: var(--foreground); }
.permissions-state .button { margin-top: 0.375rem; }
.permission-notice {
  display: flex;
  align-items: center;
  gap: 0.625rem;
  margin: 0.875rem var(--permission-row-padding) 0;
}
.permission-notice > span { flex: 1; }
.permission-notice svg { flex: none; }

@media (max-width: 600px) {
  .permissions-panel { --permission-row-padding: 0.75rem; --permission-column-gap: 0.5rem; }
  .permission-headings { display: none; }
  .permissions-heading { margin-bottom: 1.125rem; }
  .permission-search { width: 100%; }
}
</style>
