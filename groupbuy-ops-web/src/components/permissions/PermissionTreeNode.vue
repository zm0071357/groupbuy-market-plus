<script setup lang="ts">
import { computed } from 'vue'
import { ChevronRight, Folder, KeyRound, PanelTop } from 'lucide-vue-next'
import type { PermissionNode } from '../../api/ops'

const props = defineProps<{
  node: PermissionNode
  expanded: ReadonlySet<string>
  depth: number
}>()

const emit = defineEmits<{ toggle: [code: string] }>()

const isOpen = computed(() => props.expanded.has(props.node.code))
const hasChildren = computed(() => props.node.children.length > 0)
const branchId = computed(() => `permission-branch-${encodeURIComponent(props.node.code)}`)
const kindInfo = {
  DIRECTORY: { label: '目录', icon: Folder },
  MENU: { label: '菜单', icon: PanelTop },
  ACTION: { label: '操作', icon: KeyRound },
}
const kind = computed(() => Object.hasOwn(kindInfo, props.node.kind)
  ? kindInfo[props.node.kind as keyof typeof kindInfo]
  : { label: props.node.kind, icon: KeyRound })
</script>

<template>
  <li>
    <div class="permission-row" :style="{ '--permission-depth': depth }">
      <div class="permission-name">
        <button
          v-if="hasChildren"
          type="button"
          class="disclosure"
          :aria-label="`${isOpen ? '折叠' : '展开'}${node.label}`"
          :aria-expanded="isOpen"
          :aria-controls="branchId"
          @click="emit('toggle', node.code)"
        >
          <ChevronRight :size="15" :class="{ 'is-open': isOpen }" aria-hidden="true" />
          <component :is="kind.icon" :size="16" class="permission-icon" aria-hidden="true" />
          <span class="permission-label branch-label">{{ node.label }}</span>
        </button>
        <span v-else class="leaf-label">
          <component :is="kind.icon" :size="16" class="permission-icon" aria-hidden="true" />
          <span class="permission-label">{{ node.label }}</span>
        </span>
      </div>
      <code class="permission-code technical-id">{{ node.code }}</code>
      <span class="permission-kind">{{ kind.label }}</span>
    </div>
    <ul v-if="hasChildren" v-show="isOpen" :id="branchId" class="permission-branch">
      <PermissionTreeNode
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
.permission-row {
  display: grid;
  grid-template-columns: var(--permission-columns);
  align-items: center;
  column-gap: var(--permission-column-gap);
  min-height: 3rem;
  border-top: 1px solid var(--rule);
  padding: 0.3125rem var(--permission-row-padding);
}
.permission-name {
  min-width: 0;
  padding-inline-start: min(calc(var(--permission-depth) * 1.125rem), 4.5rem);
}
.disclosure,
.leaf-label {
  display: flex;
  width: 100%;
  min-height: 2.125rem;
  align-items: center;
  gap: 0.4375rem;
  border-radius: var(--radius);
  text-align: start;
}
.disclosure { width: fit-content; max-width: 100%; padding: 0.25rem 0.375rem 0.25rem 0; }
.disclosure:hover { background: var(--muted); }
.disclosure > svg,
.permission-icon { flex: none; color: var(--muted-foreground); }
.disclosure > svg:first-child { transition: transform 120ms ease; }
.disclosure > svg.is-open:first-child { transform: rotate(90deg); }
.leaf-label { padding-inline-start: 1.375rem; }
.permission-label { overflow-wrap: anywhere; }
.branch-label { font-weight: 600; }
.permission-code,
.permission-kind {
  min-width: 0;
  color: var(--muted-foreground);
  font-size: 0.875rem;
  overflow-wrap: anywhere;
}
.permission-branch { margin: 0; padding: 0; list-style: none; }

@media (max-width: 600px) {
  .permission-row {
    grid-template-columns: minmax(0, 1fr) fit-content(5.25rem);
    min-height: 3.75rem;
    row-gap: 0.125rem;
    padding-block: 0.5rem;
  }
  .permission-name {
    padding-inline-start: min(calc(var(--permission-depth) * 0.75rem), 2.25rem);
  }
  .permission-code {
    grid-column: 1;
    grid-row: 2;
    padding-inline-start: min(calc(var(--permission-depth) * 0.75rem + 3rem), 5.25rem);
  }
  .permission-kind { grid-column: 2; grid-row: 1; }
  .disclosure, .leaf-label { min-height: 2rem; }
}
</style>
