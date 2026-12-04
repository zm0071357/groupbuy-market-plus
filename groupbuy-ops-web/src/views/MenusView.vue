<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { CircleAlert, FolderTree, LoaderCircle, RefreshCw, Search, X } from 'lucide-vue-next'
import { OpsApiError, opsApi, type PermissionNode } from '../api/ops'
import MenuTreeNode from '../components/menus/MenuTreeNode.vue'
import Button from '../components/ui/Button.vue'

const menus = ref<PermissionNode[]>([])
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

function menuTree(nodes: PermissionNode[]): PermissionNode[] {
  return nodes
    .filter(node => node.kind === 'DIRECTORY' || node.kind === 'MENU')
    .map(node => ({ ...node, children: menuTree(node.children) }))
}

function filterTree(nodes: PermissionNode[], keyword: string): PermissionNode[] {
  return nodes.flatMap((node) => {
    if (node.label.toLowerCase().includes(keyword) || node.code.toLowerCase().includes(keyword)) {
      return [node]
    }
    const children = filterTree(node.children, keyword)
    return children.length ? [{ ...node, children }] : []
  })
}

function branchCodes(nodes: PermissionNode[]): string[] {
  return nodes.flatMap(node => node.children.length ? [node.code, ...branchCodes(node.children)] : [])
}

const filtered = computed(() => query.value ? filterTree(menus.value, query.value) : menus.value)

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

async function loadMenus() {
  currentRequest?.abort()
  const request = new AbortController()
  currentRequest = request
  loading.value = true
  loadError.value = ''
  try {
    const result = menuTree(await opsApi.listPermissions(request.signal))
    if (request.signal.aborted) return
    if (!loaded.value) listExpanded.value = new Set(branchCodes(result))
    menus.value = result
    loaded.value = true
  } catch (error) {
    if (request.signal.aborted) return
    if (error instanceof OpsApiError && (error.status === 401 || error.status === 403)) {
      menus.value = []
      loaded.value = false
    }
    loadError.value = error instanceof OpsApiError ? error.message : '读取菜单目录失败，请重试。'
  } finally {
    if (currentRequest === request) loading.value = false
  }
}

onMounted(() => void loadMenus())
onUnmounted(() => currentRequest?.abort())
</script>

<template>
  <section class="menus-view" aria-labelledby="menus-title">
    <header class="menus-heading">
      <div>
        <h1 id="menus-title">菜单管理</h1>
        <p>查看后端菜单目录，并打开已接入的页面。</p>
      </div>
      <Button variant="secondary" :disabled="loading" @click="loadMenus">
        <RefreshCw :size="15" :class="{ spinner: loading }" aria-hidden="true" />
        刷新
      </Button>
    </header>

    <div class="menus-panel" :aria-busy="loading">
      <div v-if="loadError && loaded" class="menu-notice form-error" role="alert">
        <CircleAlert :size="16" aria-hidden="true" />
        <span>{{ loadError }}</span>
        <Button variant="secondary" @click="loadMenus">重试</Button>
      </div>

      <div v-if="!loaded && loading" class="menus-state" role="status">
        <LoaderCircle :size="21" class="spinner" aria-hidden="true" />
        <p class="state-title">正在加载菜单目录</p>
      </div>
      <div v-else-if="!loaded && loadError" class="menus-state">
        <CircleAlert :size="22" aria-hidden="true" />
        <p class="state-title">无法加载菜单目录</p>
        <p role="alert">{{ loadError }}</p>
        <Button variant="secondary" @click="loadMenus">重试</Button>
      </div>
      <div v-else-if="!menus.length" class="menus-state">
        <FolderTree :size="22" aria-hidden="true" />
        <p class="state-title">暂无目录或菜单</p>
      </div>
      <template v-else>
        <div class="menu-toolbar">
          <div class="menu-search">
            <Search :size="16" aria-hidden="true" />
            <input
              ref="searchInput"
              v-model="search"
              class="field-input"
              type="search"
              aria-label="搜索菜单"
              placeholder="搜索菜单名称或编码"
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
          <div class="menu-headings" aria-hidden="true">
            <span>菜单名称</span>
            <span>菜单编码</span>
            <span>类型</span>
            <span>页面入口</span>
          </div>
          <ul class="menu-list" aria-label="系统菜单层级">
            <MenuTreeNode
              v-for="menu in filtered"
              :key="menu.code"
              :node="menu"
              :expanded="expanded"
              :depth="0"
              @toggle="toggleBranch"
            />
          </ul>
        </template>
        <div v-else class="menus-state" role="status">
          <Search :size="22" aria-hidden="true" />
          <p class="state-title">没有匹配的菜单</p>
          <p>试试其他名称或编码。</p>
        </div>
      </template>
    </div>
  </section>
</template>

<style scoped>
.menus-view {
  max-width: 84rem;
  margin-inline: auto;
  padding: clamp(1.125rem, 3.3vw, 2.75rem);
}
.menus-heading {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  margin-bottom: 1.5rem;
}
.menus-heading h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 680;
  letter-spacing: -0.02em;
  line-height: 1.3;
}
.menus-heading p {
  margin: 0.375rem 0 0;
  color: var(--muted-foreground);
  line-height: 1.5;
}
.menus-panel {
  --menu-columns: minmax(0, 1.15fr) minmax(0, 1fr) 4rem 6rem;
  --menu-column-gap: 1rem;
  --menu-row-padding: 1.125rem;
  min-width: 0;
  border: 1px solid var(--border);
  border-radius: 0.75rem;
  background: var(--sheet);
}
.menu-toolbar {
  padding: 0.875rem var(--menu-row-padding);
}
.menu-search {
  position: relative;
  width: min(100%, 20rem);
}
.menu-search > svg {
  position: absolute;
  inset: 50% auto auto 0.75rem;
  transform: translateY(-50%);
  pointer-events: none;
  color: var(--muted-foreground);
}
.menu-search input {
  padding-inline: 2.125rem 2.5rem;
}
.menu-search input::-webkit-search-cancel-button { appearance: none; }
.clear-search {
  position: absolute;
  inset: 50% 0.125rem auto auto;
  transform: translateY(-50%);
}
.menu-headings {
  display: grid;
  grid-template-columns: var(--menu-columns);
  column-gap: var(--menu-column-gap);
  color: var(--muted-foreground);
  padding: 0.4375rem var(--menu-row-padding) 0.6875rem;
  font-size: 0.875rem;
}
.menu-headings span:last-child { text-align: end; }
.menu-list { margin: 0; padding: 0; list-style: none; }
.menus-state {
  display: grid;
  min-height: 11rem;
  align-content: center;
  justify-items: center;
  gap: 0.5rem;
  padding: 1.5rem;
  color: var(--muted-foreground);
  text-align: center;
}
.menus-state p { margin: 0; overflow-wrap: anywhere; }
.menus-state .state-title { font-size: 0.9375rem; font-weight: 600; color: var(--foreground); }
.menus-state .button { margin-top: 0.375rem; }
.menu-notice {
  display: flex;
  align-items: center;
  gap: 0.625rem;
  margin: 0.875rem var(--menu-row-padding) 0;
}
.menu-notice > span { flex: 1; }
.menu-notice svg { flex: none; }

@media (max-width: 600px) {
  .menus-panel { --menu-row-padding: 0.75rem; --menu-column-gap: 0.5rem; }
  .menu-headings { display: none; }
  .menus-heading { margin-bottom: 1.125rem; }
  .menu-search { width: 100%; }
}
</style>
