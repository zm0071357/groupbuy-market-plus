<script setup lang="ts">
import { DialogContent, DialogDescription, DialogOverlay, DialogPortal, DialogRoot, DialogTitle } from 'reka-ui'
import { X } from 'lucide-vue-next'

const props = defineProps<{ title: string; description: string; busy: boolean }>()
const emit = defineEmits<{ close: [] }>()

function close() {
  if (!props.busy) emit('close')
}
</script>

<template>
  <DialogRoot :open="true" @update:open="(open) => !open && close()">
    <DialogPortal>
      <DialogOverlay class="config-dialog-overlay" />
      <DialogContent class="config-dialog" @interact-outside.prevent @close-auto-focus.prevent>
        <header class="config-dialog-heading">
          <div>
            <DialogTitle>{{ title }}</DialogTitle>
            <DialogDescription>{{ description }}</DialogDescription>
          </div>
          <button type="button" class="icon-button" aria-label="关闭弹窗" :disabled="busy" @click="close">
            <X :size="19" aria-hidden="true" />
          </button>
        </header>
        <slot />
      </DialogContent>
    </DialogPortal>
  </DialogRoot>
</template>

<style scoped>
.config-dialog-overlay { position: fixed; z-index: 40; inset: 0; background: rgb(41 36 33 / 42%); }
.config-dialog {
  position: fixed;
  z-index: 41;
  inset: 50% auto auto 50%;
  width: min(32rem, calc(100% - 2rem));
  max-height: calc(100dvh - 2rem);
  overflow: auto;
  overscroll-behavior: contain;
  transform: translate(-50%, -50%);
  border-radius: 12px;
  padding: 24px;
  color: var(--foreground);
  background: var(--sheet);
  box-shadow: 0 16px 44px rgb(41 36 33 / 22%);
}
.config-dialog-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}
.config-dialog-heading > div { min-width: 0; }
.config-dialog-heading h2 { margin: 0; font-size: 1.25rem; font-weight: 650; line-height: 1.35; }
.config-dialog-heading p { margin: 0.375rem 0 0; color: var(--muted-foreground); line-height: 1.6; overflow-wrap: anywhere; }
.config-dialog-heading button { margin: -8px -8px 0 0; }
@media (max-width: 600px) { .config-dialog { padding: 20px; } }
</style>
