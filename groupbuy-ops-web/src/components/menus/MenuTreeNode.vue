<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { ArrowUpRight, ChevronRight, Folder, PanelTop } from 'lucide-vue-next'
import type { PermissionNode } from '../../api/ops'
import { ALL_NAVIGATION, canAccessNavigation } from '../../system-navigation'
import { useSessionStore } from '../../stores/session'

const props = defineProps<{
  node: PermissionNode
  expanded: ReadonlySet<string>
  depth: number
}>()

const emit = defineEmits<{ toggle: [code: string] }>()

const session = useSessionStore()
const isDirectory = computed(() => props.node.kind === 'DIRECTORY')
const isOpen = computed(() => props.expanded.has(props.node.code))
const hasChildren = computed(() => props.node.children.length > 0)
const branchId = computed(() => `menu-branch-${encodeURIComponent(props.node.code)}`)
const entry = computed(() => isDirectory.value
  ? undefined
  : ALL_NAVIGATION.find(item => item.menuCode === props.node.code))
</script>

<template>
  <li>
    <div class="menu-row" :style="{ '--menu-depth': depth }">
      <div class="menu-name">
        <button
          v-if="hasChildren"
          type="button"
          class="menu-disclosure"
          :aria-label="`${isOpen ? '折叠' : '展开'}${node.label}`"
          :aria-expanded="isOpen"
          :aria-controls="branchId"
          @click="emit('toggle', node.code)"
        >
          <ChevronRight :size="15" :class="{ 'is-open': isOpen }" aria-hidden="true" />
          <component :is="isDirectory ? Folder : PanelTop" :size="16" aria-hidden="true" />
          <span>{{ node.label }}</span>
        </button>
        <span v-else class="menu-leaf">
          <component :is="isDirectory ? Folder : PanelTop" :size="16" aria-hidden="true" />
          <span>{{ node.label }}</span>
        </span>
      </div>
      <code class="menu-code technical-id">{{ node.code }}</code>
      <span class="menu-kind">{{ isDirectory ? '目录' : '菜单' }}</span>
      <div class="menu-entry">
        <RouterLink
          v-if="entry && canAccessNavigation(entry, session.hasPermission)"
          :to="{ name: entry.name }"
          class="menu-link"
          :aria-label="`打开${node.label}`"
        >
          打开 <ArrowUpRight :size="14" aria-hidden="true" />
        </RouterLink>
        <span v-else-if="entry">无访问权限</span>
        <span v-else-if="!isDirectory">待接入</span>
        <span v-else aria-hidden="true">—</span>
      </div>
    </div>
    <ul v-if="hasChildren" v-show="isOpen" :id="branchId" class="menu-branch">
      <MenuTreeNode
        v-for="child in node.children"
        :key="child.code"
        :node="child"
        :expanded="expanded"
        :depth="depth + 1"
        @toggle="emit('toggle', $event)"
      />
    </ul>
  </li>
</template>

<style scoped>
.menu-row {
  display: grid;
  grid-template-columns: var(--menu-columns);
  align-items: center;
  min-height: 3rem;
  column-gap: var(--menu-column-gap);
  border-top: 1px solid var(--rule);
  padding: 0.3125rem var(--menu-row-padding);
}
.menu-name {
  min-width: 0;
  padding-inline-start: min(calc(var(--menu-depth) * 1.125rem), 4.5rem);
}
.menu-disclosure,
.menu-leaf {
  display: flex;
  min-height: 2.125rem;
  align-items: center;
  gap: 0.4375rem;
  border-radius: var(--radius);
  line-height: 1.5;
}
.menu-disclosure {
  width: fit-content;
  max-width: 100%;
  padding: 0.25rem 0.375rem 0.25rem 0;
  text-align: start;
  font-weight: 600;
}
.menu-disclosure:hover { background: var(--muted); }
.menu-disclosure svg,
.menu-leaf svg { flex: none; color: var(--muted-foreground); }
.menu-disclosure svg:first-child { transition: transform 120ms ease; }
.menu-disclosure svg.is-open:first-child { transform: rotate(90deg); }
.menu-leaf { padding-inline-start: 1.375rem; }
.menu-name span,
.menu-code,
.menu-entry { overflow-wrap: anywhere; }
.menu-code,
.menu-kind,
.menu-entry {
  min-width: 0;
  color: var(--muted-foreground);
  font-size: 0.875rem;
}
.menu-entry { justify-self: end; text-align: end; }
.menu-link {
  display: inline-flex;
  min-height: 2rem;
  align-items: center;
  gap: 0.1875rem;
  color: var(--primary);
  text-decoration: underline;
}
.menu-link:hover { color: var(--primary-hover); text-decoration-thickness: 2px; }
.menu-branch { margin: 0; padding: 0; list-style: none; }

@media (max-width: 600px) {
  .menu-row {
    grid-template-columns: minmax(0, 1fr) fit-content(6rem);
    min-height: 3.75rem;
    row-gap: 0.0625rem;
    padding-block: 0.5rem;
  }
  .menu-name {
    padding-inline-start: min(calc(var(--menu-depth) * 0.75rem), 2.25rem);
  }
  .menu-code {
    grid-column: 1;
    grid-row: 2;
    padding-inline-start: min(calc(var(--menu-depth) * 0.75rem + 1.375rem), 3.625rem);
  }
  .menu-kind { grid-column: 2; grid-row: 1; justify-self: end; }
  .menu-entry { grid-column: 2; grid-row: 2; }
}
</style>
