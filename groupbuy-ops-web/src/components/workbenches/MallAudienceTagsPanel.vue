<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { Plus, Search } from 'lucide-vue-next'
import { audienceTagsApi, type AudienceTag } from '../../api/audience-tags'
import { ShopWorkspaceError } from '../../api/shop-workspace'
import ConfigDialog from '../config/ConfigDialog.vue'
import Button from '../ui/Button.vue'
import { useAudienceTagPage } from '../useAudienceTagPage'
import { isScopeExpired, operationsError } from './operations-display'

const props = defineProps<{ token: string }>()
const emit = defineEmits<{ sessionFailure: [failure: unknown] }>()
const { keyword, rows, cursor, loading, error, load } = useAudienceTagPage(
  (term, after, signal, interactive) => audienceTagsApi.list(props.token, term, after, signal, interactive),
  failure => handleFailure(failure, '加载人群标签失败，请重试。'),
)
const editing = ref(false)
const isOpen = ref(false)
const saving = ref(false)
const saveError = ref('')
const notice = ref('')
const draft = reactive<AudienceTag>({ tagId: '', tagName: '', enabled: true, availableToShops: false })
let write: AbortController | undefined
let returnFocus: HTMLElement | null = null

function handleFailure(failure: unknown, fallback: string) {
  if (isScopeExpired(failure)) emit('sessionFailure', failure)
  if (failure instanceof ShopWorkspaceError && failure.status === 409) return failure.info || fallback
  return operationsError(failure, fallback)
}

function open(event: MouseEvent, tag?: AudienceTag) {
  returnFocus = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
  editing.value = Boolean(tag)
  Object.assign(draft, tag ?? { tagId: '', tagName: '', enabled: true, availableToShops: false })
  saveError.value = ''
  notice.value = ''
  isOpen.value = true
}

function close() {
  isOpen.value = false
  void nextTick(() => returnFocus?.focus())
}

async function save() {
  if (saving.value) return
  const { tagId, ...body } = draft
  const tagName = body.tagName.trim()
  if (!tagName) {
    saveError.value = '请填写标签名称。'
    return
  }

  const current = new AbortController()
  write = current
  saveError.value = ''
  saving.value = true
  try {
    const input = { ...body, tagName }
    if (editing.value) await audienceTagsApi.update(props.token, tagId, input, current.signal)
    else await audienceTagsApi.create(props.token, { tagId, ...input }, current.signal)
    if (current.signal.aborted) return
    notice.value = editing.value ? '人群标签已更新。' : '人群标签已登记。'
    close()
    await load()
  } catch (failure) {
    if (!current.signal.aborted) saveError.value = handleFailure(failure, '保存人群标签失败，请重试。')
  } finally {
    saving.value = false
  }
}

onMounted(() => void load(false, false))
onUnmounted(() => write?.abort())
</script>

<template>
  <section class="wb-panel" aria-labelledby="mall-audience-tags-title" :aria-busy="loading || saving">
    <header class="wb-panel-heading">
      <h2 id="mall-audience-tags-title">人群标签</h2>
      <Button :disabled="saving" @click="open($event)"><Plus :size="16" aria-hidden="true" /> 登记标签</Button>
    </header>
    <div class="tag-body">
      <p class="wb-muted">登记商城用户资格查询返回的标签，供大促和店铺日常拼团限定参与人群。</p>
      <form class="wb-controls tag-filter" aria-label="搜索人群标签" @submit.prevent="load()">
        <label class="sr-only" for="mall-audience-search">标签名称或 ID</label>
        <input id="mall-audience-search" v-model="keyword" class="field-input" type="search" maxlength="128"
          placeholder="搜索标签名称或 ID">
        <Button type="submit" variant="secondary" :disabled="loading"><Search :size="16" aria-hidden="true" /> 搜索</Button>
      </form>
      <p v-if="notice" role="status">{{ notice }}</p>
      <p v-if="loading" class="wb-muted" role="status">正在加载人群标签…</p>
      <div v-else-if="error" class="wb-inline-error" role="alert">
        <p>{{ error }}</p><Button variant="secondary" @click="load()">重试</Button>
      </div>
      <p v-else-if="!rows.length" class="wb-muted">{{ keyword.trim() ? '没有匹配的标签。' : '还没有登记人群标签。' }}</p>
      <table v-if="rows.length" class="wb-table">
        <caption class="sr-only">已登记人群标签</caption>
        <thead>
          <tr><th scope="col">标签名称</th><th scope="col">标签 ID</th><th scope="col">状态</th><th scope="col">使用范围</th><th scope="col">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="tag in rows" :key="tag.tagId">
            <th scope="row">{{ tag.tagName }}</th>
            <td><span class="wb-mobile-label" aria-hidden="true">标签 ID</span><span class="technical-id">{{ tag.tagId }}</span></td>
            <td><span class="wb-mobile-label" aria-hidden="true">状态</span>{{ tag.enabled ? '已启用' : '已停用' }}</td>
            <td><span class="wb-mobile-label" aria-hidden="true">使用范围</span>{{ tag.availableToShops ? '商城和店铺可选' : '仅商城可选' }}</td>
            <td><span class="wb-mobile-label" aria-hidden="true">操作</span>
              <Button variant="secondary" :disabled="saving" :aria-label="'编辑 ' + tag.tagName" @click="open($event, tag)">编辑</Button>
            </td>
          </tr>
        </tbody>
      </table>
      <Button v-if="cursor" variant="ghost" :disabled="loading" @click="load(true)">加载更多标签</Button>
    </div>
    <ConfigDialog v-if="isOpen" :title="editing ? '编辑人群标签' : '登记人群标签'"
      :description="editing ? '停用后，待发布活动需要重新选择标签。已发布活动沿用原标签。' : '标签 ID 须与商城用户资格查询返回的 ID 一致，保存后不可修改。'"
      :busy="saving" @close="close">
      <form class="tag-dialog-form" @submit.prevent="save">
        <label class="field-label">标签 ID
          <input v-model.trim="draft.tagId" class="field-input technical-id" required maxlength="64"
            pattern="[A-Za-z0-9][A-Za-z0-9._:\-]{0,63}" title="1 至 64 个字符，以字母或数字开头，可包含点、下划线、冒号和连字符"
            :readonly="editing" :disabled="saving" spellcheck="false" autocomplete="off">
        </label>
        <label class="field-label">标签名称
          <input v-model.trim="draft.tagName" class="field-input" required maxlength="128" :disabled="saving">
        </label>
        <label class="tag-checkbox"><input v-model="draft.enabled" type="checkbox" :disabled="saving"> 启用标签</label>
        <label class="tag-checkbox"><input v-model="draft.availableToShops" type="checkbox" :disabled="saving"> 允许店铺用于日常拼团</label>
        <p v-if="saveError" class="form-error" role="alert">{{ saveError }}</p>
        <div class="tag-dialog-actions">
          <Button variant="secondary" :disabled="saving" @click="close">取消</Button>
          <Button type="submit" :disabled="saving">{{ saving ? '正在保存…' : '保存标签' }}</Button>
        </div>
      </form>
    </ConfigDialog>
  </section>
</template>

<style scoped>
.tag-body { display: grid; gap: .75rem; min-width: 0; padding: .85rem 1rem; }
.tag-body p { margin: 0; }
.tag-filter { max-width: 27rem; }
.tag-filter input { flex: 1 1 12rem; min-width: 0; }
.tag-dialog-form { display: grid; gap: .75rem; }
.tag-dialog-actions { display: flex; flex-wrap: wrap; justify-content: flex-end; gap: .5rem; }
.tag-checkbox { display: flex; align-items: center; gap: .5rem; min-height: var(--control-height, 36px); }
</style>
