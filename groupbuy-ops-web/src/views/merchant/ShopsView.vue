<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { RefreshCw } from 'lucide-vue-next'
import { errorMessage, merchantApi, type Shop, type ShopPage } from '../../api/merchant'
import { OpsApiError, platformApi } from '../../api/ops'
import { validEmailCode } from '../../api/email'
import { useSessionStore } from '../../stores/session'
import Button from '../../components/ui/Button.vue'
import EmailCodeField from '../../components/EmailCodeField.vue'
import '../../components/workflows/workflows.css'

type ShopList = 'pending' | 'owned'
interface Section {
  key: ShopList
  title: string
  empty: string
  items: Shop[]
  nextAfter: string | null
  failedAfter: string | null
  loading: boolean
  error: string
  fetchPage: (after: string | null, signal: AbortSignal) => Promise<ShopPage>
}

const session = useSessionStore()
const email = computed(() => session.merchant?.email.trim().toLowerCase() ?? '')
const sections = reactive<Section[]>([
  {
    key: 'pending', title: '待确认关联', empty: '暂无待确认的商铺。',
    items: [], nextAfter: null, failedAfter: null, loading: true, error: '',
    fetchPage: merchantApi.listPendingShops,
  },
  {
    key: 'owned', title: '已授权商铺', empty: '暂无已授权的商铺。商铺完成开户并关联当前账号后会在此显示。',
    items: [], nextAfter: null, failedAfter: null, loading: true, error: '',
    fetchPage: merchantApi.listShops,
  },
])
const [pending, owned] = sections
const visibleSections = computed(() => sections.filter(section => section.key === 'owned'
  || section.items.length > 0 || section.nextAfter || section.loading || section.error))
const loading = computed(() => sections.some(section => section.loading))
const requests = new Map<ShopList, AbortController>()
const code = ref('')
const sending = ref(false)
const verifying = ref(false)
const accepting = ref<string | null>(null)
const actionError = ref('')
const success = ref('')
const heading = ref<HTMLHeadingElement | null>(null)

async function load(section: Section, after: string | null = null) {
  requests.get(section.key)?.abort()
  const current = new AbortController()
  requests.set(section.key, current)
  section.loading = true
  section.error = ''
  try {
    const page = await section.fetchPage(after, current.signal)
    if (current.signal.aborted) return
    section.items = after ? [...section.items, ...page.items] : page.items
    section.nextAfter = page.nextAfter
  } catch (failure) {
    if (current.signal.aborted) return
    section.error = errorMessage(failure, '商铺列表加载失败，请重试。')
    section.failedAfter = after
  } finally {
    if (requests.get(section.key) === current) section.loading = false
  }
}

function refresh() {
  void load(pending)
  void load(owned)
}

async function verify() {
  if (verifying.value || sending.value || !validEmailCode(code.value)) return
  verifying.value = true
  actionError.value = ''
  success.value = ''
  try {
    const confirmed = await session.verifyShopAccess(code.value)
    code.value = ''
    if (confirmed) success.value = '邮箱已验证，请确认需要关联的商铺。'
    else await load(pending)
    await nextTick(() => heading.value?.focus())
  } catch (failure) {
    actionError.value = failure instanceof OpsApiError
      ? failure.message : errorMessage(failure, '邮箱验证失败，请重试。')
  } finally {
    verifying.value = false
  }
}

async function accept(shop: Shop) {
  if (accepting.value || !session.canConfirmShopAccess) return
  accepting.value = shop.shopAccountId
  actionError.value = ''
  success.value = ''
  try {
    const accepted = await session.acceptShop(shop.shopAccountId)
    pending.items = pending.items.filter(item => item.shopAccountId !== accepted.shopAccountId)
    success.value = `已关联商铺「${accepted.shopName}」。`
    await nextTick(() => heading.value?.focus())
    await load(owned)
  } catch (failure) {
    actionError.value = errorMessage(failure, '关联商铺失败，请重试。')
  } finally {
    accepting.value = null
  }
}

onMounted(refresh)
onUnmounted(() => requests.forEach(request => request.abort()))
</script>

<template>
  <section class="workflow-view" aria-labelledby="my-shops-title">
    <header class="workflow-heading">
      <h1 id="my-shops-title" ref="heading" tabindex="-1">我的商铺</h1>
      <Button variant="secondary" :disabled="loading || verifying || Boolean(accepting)" @click="refresh">
        <RefreshCw :size="16" aria-hidden="true" /> 刷新
      </Button>
    </header>
    <p v-if="success" class="workflow-success shop-list-notice" role="status">{{ success }}</p>
    <p v-if="actionError" class="form-error shop-list-notice" role="alert">{{ actionError }}</p>
    <section
      v-for="section in visibleSections" :key="section.key" class="workflow-panel workflow-panel-body"
      :aria-labelledby="`my-shops-${section.key}`" :aria-busy="section.loading"
    >
      <h2 :id="`my-shops-${section.key}`">{{ section.title }}</h2>
      <form
        v-if="section.key === 'pending' && section.items.length && !session.canConfirmShopAccess"
        class="workflow-form shop-proof" @submit.prevent="verify"
      >
        <p>验证 {{ email }} 后，可确认这些商铺与当前账号的关联。</p>
        <EmailCodeField
          v-model="code" v-model:sending="sending" :email="email"
          purpose="login" :send="platformApi.sendLoginCode" :disabled="verifying"
        />
        <div><Button type="submit" :disabled="verifying || sending">{{ verifying ? '验证中…' : '验证邮箱' }}</Button></div>
      </form>
      <ul v-if="section.items.length" class="shop-rows">
        <li v-for="shop in section.items" :key="shop.shopAccountId" class="shop-row">
          <div class="shop-row-identity">
            <strong :title="shop.shopName">{{ shop.shopName }}</strong>
            <p>所属商城 <span class="technical-id">{{ shop.mallId }}</span></p>
            <p>商城侧编号 <span class="technical-id">{{ shop.externalShopId }}</span></p>
          </div>
          <RouterLink
            v-if="section.key === 'owned'"
            :to="{ name: 'merchant-shop', params: { id: shop.shopAccountId } }"
            class="button button-secondary"
          >
            进入商铺
          </RouterLink>
          <Button
            v-else-if="session.canConfirmShopAccess" variant="secondary"
            :disabled="Boolean(accepting) || section.loading" @click="accept(shop)"
          >
            {{ accepting === shop.shopAccountId ? '正在关联…' : '确认关联' }}
          </Button>
        </li>
      </ul>
      <p v-if="section.loading" class="shop-list-state" role="status">正在加载商铺</p>
      <div v-else-if="section.error" class="workflow-actions">
        <p class="form-error" role="alert">{{ section.error }}</p>
        <Button variant="secondary" @click="load(section, section.failedAfter)">重试</Button>
      </div>
      <p v-else-if="!section.items.length" class="shop-list-state">{{ section.nextAfter ? '当前这批暂无可查看的商铺，可继续加载。' : section.empty }}</p>
      <Button
        v-if="section.nextAfter && !section.error" class="shop-load-more" variant="secondary"
        :disabled="section.loading || Boolean(accepting)" @click="load(section, section.nextAfter)"
      >
        加载更多
      </Button>
    </section>
  </section>
</template>

<style scoped>
.shop-proof { max-width: 34rem; margin-bottom: 1rem; }
.shop-proof p, .shop-list-state { color: var(--muted-foreground); }
.shop-list-notice { margin: 0 0 1rem; overflow-wrap: anywhere; }
.shop-row { display: flex; align-items: center; justify-content: space-between; gap: 1rem; border-top: 1px solid var(--rule); padding: .875rem 0; }
.shop-row:last-child { padding-bottom: 0; }
.shop-row-identity { min-width: 0; overflow-wrap: anywhere; }
.shop-row-identity strong { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; }
.shop-row-identity p { color: var(--muted-foreground); font-size: .875rem; }
.shop-load-more { margin-top: 1rem; }
.shop-rows + .shop-list-state { margin-top: 1rem; }
@media (max-width: 600px) {
  .shop-row .button { min-height: 44px; padding-inline: .5rem; }
}
</style>
