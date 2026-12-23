<script setup lang="ts">
import { computed, nextTick, reactive, ref, useId, watch } from 'vue'
import { Search, X } from 'lucide-vue-next'
import type { AudienceTag, AudienceTagMatchMode, LoadAudienceTags } from '../api/audience-tags'
import Button from './ui/Button.vue'
import { useAudienceTagPage } from './useAudienceTagPage'

const props = defineProps<{
  modelValue: string[]
  matchMode: AudienceTagMatchMode
  initialTag?: { id: string; name: string } | null
  loadTags: LoadAudienceTags
  disabled?: boolean
  describeFailure: (failure: unknown) => string
}>()
const emit = defineEmits<{
  'update:modelValue': [tagIds: string[]]
  'update:matchMode': [mode: AudienceTagMatchMode]
}>()
const inputId = useId()
const open = ref(false)
const names = reactive(new Map<string, string>())
const selectedTagIds = computed(() => new Set(props.modelValue))
const searchInput = ref<HTMLInputElement>()
const toggle = ref<InstanceType<typeof Button>>()
const { keyword, rows, cursor, loading, error, load } = useAudienceTagPage(
  (term, after, signal) => props.loadTags(term, after, signal), failure => props.describeFailure(failure),
)

watch(() => props.initialTag, tag => {
  if (tag) names.set(tag.id, tag.name)
}, { immediate: true })
watch(rows, tags => tags.forEach(tag => names.set(tag.tagId, tag.tagName)))

function togglePicker() {
  open.value = !open.value
  if (open.value) {
    void load()
    void nextTick(() => searchInput.value?.focus())
  }
}

function toggleTag(tag: AudienceTag) {
  if (selectedTagIds.value.has(tag.tagId)) {
    removeTag(tag.tagId)
  } else {
    emit('update:modelValue', [...props.modelValue, tag.tagId])
  }
}

function removeTag(tagId: string) {
  setTags(props.modelValue.filter(id => id !== tagId))
}

function setTags(tagIds: string[]) {
  emit('update:modelValue', tagIds)
  if (tagIds.length === 0) emit('update:matchMode', 'ANY')
}

function removeSelected(tagId: string) {
  removeTag(tagId)
  focusPicker()
}

function clearTags() {
  setTags([])
  focusPicker()
}

function focusPicker() {
  void nextTick(() => (toggle.value?.$el as HTMLButtonElement | undefined)?.focus())
}
</script>

<template>
  <div class="audience-picker">
    <div class="audience-summary">
      <div class="audience-selection">
        <strong v-if="!modelValue.length">不限人群</strong>
        <ul v-else class="audience-selected" aria-label="已选人群标签">
          <li v-for="id in modelValue" :key="id">
            <span :title="id">{{ names.get(id) ?? id }}</span>
            <Button type="button" variant="ghost" class="audience-remove" :disabled="disabled"
              :aria-label="'移除 ' + (names.get(id) ?? id)" @click="removeSelected(id)">
              <X :size="14" aria-hidden="true" />
            </Button>
          </li>
        </ul>
      </div>
      <div class="audience-actions">
        <Button v-if="modelValue.length" variant="ghost" :disabled="disabled" @click="clearTags">取消限制</Button>
        <Button ref="toggle" variant="secondary" :aria-expanded="open" :disabled="disabled" @click="togglePicker">
          {{ open ? '收起' : '选择标签' }}
        </Button>
      </div>
    </div>
    <fieldset v-if="modelValue.length > 1" class="audience-mode" :disabled="disabled">
      <legend>匹配方式</legend>
      <div class="audience-mode-options">
        <label>
          <input type="radio" :name="inputId + '-match'" :checked="matchMode === 'ANY'" @change="emit('update:matchMode', 'ANY')">
          满足任一标签
        </label>
        <label>
          <input type="radio" :name="inputId + '-match'" :checked="matchMode === 'ALL'" @change="emit('update:matchMode', 'ALL')">
          满足全部标签
        </label>
      </div>
    </fieldset>
    <template v-if="open">
      <div class="audience-search">
        <label class="sr-only" :for="inputId">标签名称或 ID</label>
        <input :id="inputId" ref="searchInput" v-model="keyword" class="field-input" type="search" maxlength="128"
          placeholder="搜索标签名称或 ID" :disabled="disabled" @keydown.enter.prevent="load()">
        <Button variant="secondary" :disabled="loading || disabled" @click="load()">
          <Search :size="16" aria-hidden="true" /> 搜索
        </Button>
      </div>
      <p v-if="loading" role="status">正在加载人群标签…</p>
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
      <p v-else-if="!loading && !rows.length">暂无可选标签。</p>
      <ul v-if="rows.length" class="audience-results" aria-label="可选人群标签">
        <li v-for="tag in rows" :key="tag.tagId">
          <label>
            <input type="checkbox" :checked="selectedTagIds.has(tag.tagId)"
              :disabled="disabled" @change="toggleTag(tag)">
            <span><strong>{{ tag.tagName }}</strong><span class="technical-id">{{ tag.tagId }}</span></span>
          </label>
        </li>
      </ul>
      <div v-if="cursor" class="audience-actions">
        <Button variant="ghost" :disabled="loading || disabled" @click="load(true)">加载更多标签</Button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.audience-picker { display: grid; gap: .625rem; min-width: 0; }
.audience-summary { display: flex; align-items: center; flex-wrap: wrap; gap: .625rem 1rem; min-width: 0; border: 1px solid var(--border); border-radius: var(--radius); padding: .625rem .75rem; }
.audience-selection { flex: 1 1 12rem; min-width: 0; }
.audience-selected { display: flex; flex-wrap: wrap; gap: .375rem; padding: 0; margin: 0; list-style: none; }
.audience-selected li { display: flex; align-items: center; gap: .25rem; max-width: 100%; padding-inline: .5rem .125rem; border: 1px solid var(--border); border-radius: var(--radius); }
.audience-selected li > span { min-width: 0; overflow-wrap: anywhere; }
.audience-remove { padding-inline: .4rem; }
.audience-actions, .audience-search, .audience-mode-options { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; }
.audience-search input { flex: 1 1 12rem; min-width: 0; }
.audience-mode { min-width: 0; border: 0; padding: 0; margin: 0; }
.audience-mode legend { font-weight: 600; margin-bottom: .25rem; }
.audience-mode-options { gap: .25rem 1rem; }
.audience-mode label, .audience-results label { display: flex; align-items: center; gap: .5rem; min-height: var(--control-height, 36px); }
.audience-picker p { margin: 0; }
.audience-results .technical-id { color: var(--muted-foreground); font-size: .8125rem; }
.audience-results { margin: 0; padding: 0 .75rem; list-style: none; border: 1px solid var(--border); border-radius: var(--radius); }
.audience-results li { padding-block: .375rem; }
.audience-results li + li { border-block-start: 1px solid var(--rule); }
.audience-results label > span { min-width: 0; overflow-wrap: anywhere; }
.audience-results .technical-id { display: block; }
</style>
