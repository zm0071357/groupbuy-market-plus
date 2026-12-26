<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowRight, CheckCircle2, CircleAlert, Search } from 'lucide-vue-next'
import Button from '../ui/Button.vue'
import { toolsApi, type CallEntry, type Trace } from '../../api/developer-tools'
import { callHint, operations, traceKey, traceTypes, when } from './tools-model'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId:string; tracing:boolean }>()
const emit = defineEmits<{ forbidden:[] }>()
const route = useRoute()
const kinds: Record<string,string> = { API:'接口调用', SERVICE:'商城服务', NOTIFY:'交易通知' }
const kind = ref(route.query.kind === 'NOTIFY' ? 'NOTIFY' : 'API')
const test = ref(route.query.test === 'true' ? 'true' : '')
const status = ref('')
const days = ref('0')
const operation = ref('')
const type = ref(typeof route.query.type==='string' && Object.hasOwn(traceTypes,route.query.type) ? route.query.type : 'OUT_TRADE_NO')
const key = ref(typeof route.query.key==='string' ? route.query.key : '')
const orderStates = ['待付款','已付款待成团','已退单','已关单','成团结算完成']
const teamStates = ['拼团中','已成团','成团失败','成团后有退单']
const notifyStates = ['等待投递','已确认','等待重试','重试耗尽']
const serviceKeys = ['SHOP_AUTH','SHOP_PROFILE','SKU_SEARCH','SKU_VERIFY','CUSTOMER']
const noticeKeys = ['TEAM_NOTIFY','ORDER_CLOSE','TEST_NOTIFY']
const visibleOps = computed(() => kind.value === 'SERVICE' ? serviceKeys : kind.value === 'NOTIFY' ? noticeKeys : Object.keys(operations).slice(0,12))
const items = ref<CallEntry[]>([])
const snapshot = ref<Trace>()
const loading = ref(false)
const error = ref('')
const complete = ref(false)
const before = ref<string|null>(null)
let request:AbortController | undefined
let submitted = new URLSearchParams()
const timeline = computed(() => {
  const entries = items.value.map(c => ({
    id:'call'+c.id, time:c.createdAt, title:(c.testMode ? '测试 · ' : '') + (operations[c.operation] ?? c.operation),
    detail:[c.outTradeNo,c.eventId,c.httpStatus && 'HTTP '+c.httpStatus,c.code,c.elapsedMs+' ms'].filter(Boolean).join(' · '),
    ok:c.succeeded, hint:c.succeeded ? '' : callHint(c.code),
  }))
  if (snapshot.value) {
    for (const order of snapshot.value.orders) {
      const detail = order.outTradeNo + ' · ' + order.orderId
      entries.push({ id:'open'+order.orderId,time:order.createdAt,title:'锁单记录创建',detail,ok:true,hint:'' })
      if (order.paidAt) entries.push({ id:'pay'+order.orderId,time:order.paidAt,title:'渠道付款时间',detail,ok:true,hint:'' })
      if (order.refundAt) entries.push({ id:'refund'+order.orderId,time:order.refundAt,title:'整单退款完成',detail,ok:true,hint:'' })
    }
    for (const task of snapshot.value.tasks) {
      entries.push({ id:'notice'+task.eventId,time:task.createdAt,title:'通知任务创建',detail:task.eventId,ok:true,hint:'' })
    }
  }
  return entries.sort((a,b)=>Date.parse(a.time)-Date.parse(b.time))
})

function clear() {
  request?.abort()
  loading.value = false
  complete.value = false
  before.value = null
  items.value = []
  snapshot.value = undefined
  error.value = ''
}
function changeKind(next:string) {
  if (next === kind.value) return
  clear()
  kind.value = next
  operation.value = status.value = key.value = test.value = ''
  type.value = next==='NOTIFY'?'EVENT_ID':next==='SERVICE'?'REQUEST_ID':'OUT_TRADE_NO'
  void load()
}
async function load(more=false) {
  if (loading.value || (more && !before.value)) return
  if (!more) {
    clear()
    if ((props.tracing || key.value) && !traceKey(key.value)) {
      error.value='编号须为 1 至 128 位，首位为字母或数字，仅支持字母、数字、点、下划线、冒号和连字符。'
      return
    }
    submitted = new URLSearchParams({limit:'30'})
    if (!props.tracing) {
      submitted.set('kind',kind.value)
      submitted.set('days',days.value)
      if (test.value) submitted.set('test',test.value)
      if (status.value) submitted.set('passed',status.value)
      if (operation.value) submitted.set('operation',operation.value)
    }
    if (key.value) {
      submitted.set('keyType',type.value)
      submitted.set('key',key.value)
    }
  }
  const query = new URLSearchParams(submitted)
  if (more && before.value) query.set('before',before.value)
  const active = request = new AbortController()
  loading.value = true
  error.value = ''
  try {
    const trace = props.tracing ? await toolsApi.trace(props.mallId,query,active.signal) : undefined
    const page = trace ? trace.calls : await toolsApi.logs(props.mallId,query,active.signal)
    if (active.signal.aborted) return
    if (!Array.isArray(page?.items) || (page.nextBefore && page.nextBefore===before.value)) throw new Error()
    if (trace) snapshot.value=trace
    items.value = more ? [...items.value,...page.items] : page.items
    before.value=page.nextBefore
    complete.value=true
  } catch (e) {
    if (active.signal.aborted) return
    if ((e as { status?:number })?.status===403) { clear();emit('forbidden');return }
    error.value = developerMallError(e,'读取记录失败，请稍后重试。')
  } finally { if (request===active) loading.value=false }
}
function traceDestination(row:CallEntry) {
  if (row.testMode) return undefined
  const pair = row.eventId ? ['EVENT_ID',row.eventId] : row.outTradeNo ? ['OUT_TRADE_NO',row.outTradeNo] :
    row.teamId ? ['TEAM_ID',row.teamId] : row.orderId ? ['ORDER_ID',row.orderId] : null
  return pair && { name:'developer-mall',params:{mallId:props.mallId},query:{view:'trace',type:pair[0],key:pair[1]} }
}
watch([key,type,status,days,operation,test],clear,{flush:'sync'})
if (!props.tracing || key.value) void load()
onUnmounted(clear)
</script>

<template>
  <div class="dev-tools">
    <div v-if="tracing" class="tools-heading">
      <div><h2>交易追踪</h2><p>输入完整编号，查询订单、组队、通知状态及可关联的调用记录。</p></div>
    </div>
    <div v-else class="tools-actions">
      <Button v-for="(label,k) in kinds" :key="k" :variant="kind===k?'primary':'secondary'" :aria-pressed="kind===k" @click="changeKind(k)">{{ label }}</Button>
    </div>
    <form class="tools-filter" :class="{compact:tracing}" @submit.prevent="load()">
      <label class="field-label">查询方式
        <select v-model="type" class="field-input">
          <option v-for="(label,id) in traceTypes" :key="id" :value="id">{{ label }}</option>
          <option v-if="!tracing" value="REQUEST_ID">请求编号</option>
        </select>
      </label>
      <label class="field-label key-filter">业务编号
        <input v-model="key" class="field-input" maxlength="128" :required="tracing" autocomplete="off" :placeholder="tracing ? '请输入完整编号' : '可选，精确匹配'" />
      </label>
      <template v-if="!tracing">
        <label class="field-label">时间范围<select v-model="days" class="field-input"><option value="0">保留期内</option><option value="1">最近 24 小时</option><option value="7">最近 7 天</option><option value="30">最近 30 天</option></select></label>
        <label class="field-label">操作<select v-model="operation" class="field-input"><option value="">全部操作</option><option v-for="o in visibleOps" :key="o" :value="o">{{ operations[o] }}</option></select></label>
        <label class="field-label">调用结果<select v-model="status" class="field-input"><option value="">全部结果</option><option value="true">成功</option><option value="false">失败</option></select></label>
        <label v-if="kind!=='API'" class="field-label">来源<select v-model="test" class="field-input"><option value="">全部来源</option><option value="false">业务调用</option><option value="true">接口联调</option></select></label>
      </template>
      <Button type="submit" :disabled="loading"><Search :size="15" /> {{ loading ? '查询中…' : tracing ? '追踪交易' : '查询' }}</Button>
    </form>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <template v-if="tracing && snapshot">
      <section v-if="snapshot.team" class="tools-summary">
        <div class="tools-heading">
          <div><h2>{{ snapshot.team.virtualCompleted ? '虚拟成团' : teamStates[snapshot.team.status] ?? '待核对' }}</h2>
            <p class="technical-id">{{ snapshot.team.teamId }}</p></div>
          <div>付款 {{ snapshot.team.completeCount }} / {{ snapshot.team.targetCount }} 人 · 锁单 {{ snapshot.team.lockCount }} 笔</div>
        </div>
        <p>组队截止 {{ when(snapshot.team.deadline) }}</p>
        <div v-for="order in snapshot.orders" :key="order.orderId" class="tools-summary-row">
          <span>商城订单 <code>{{ order.outTradeNo }}</code></span>
          <span>拼团订单 <code>{{ order.orderId }}</code></span>
          <strong>{{ orderStates[order.status] ?? '待核对' }}</strong>
        </div>
        <div v-for="task in snapshot.tasks" :key="task.eventId" class="tools-summary-row">
          <code>{{ task.eventId }}</code>
          <span>已投递 {{ task.attempts }} 次<span v-if="task.nextAt && [0,2].includes(task.status)"> · 最早再投 {{ when(task.nextAt) }}</span></span>
          <strong :class="{bad:task.status===3}">{{ notifyStates[task.status] ?? '待核对' }}</strong>
        </div>
        <p v-if="snapshot.truncated">订单或通知超过 100 条，请使用更具体的编号定位。</p>
      </section>
      <p v-else-if="items.length" class="tools-muted">仅查到调用记录，尚未找到对应的交易快照。</p>
      <section v-if="timeline.length">
        <h2>时间线</h2>
        <p v-if="!items.length" class="tools-muted">暂无保留期内的调用记录，以下仅展示现有业务时间。</p>
        <ol class="trace-list">
          <li v-for="item in timeline" :key="item.id">
            <time>{{ when(item.time) }}</time>
            <component :is="item.ok?CheckCircle2:CircleAlert" :size="17" :class="item.ok?'ok':'bad'" />
            <div><strong>{{ item.title }}</strong><p class="tools-muted">{{ item.detail }}</p><p v-if="item.hint" class="bad">{{ item.hint }}</p></div>
          </li>
        </ol>
      </section>
      <p v-else class="tools-muted">本商城未查到匹配的交易或调用记录。</p>
    </template>
    <template v-if="!tracing && complete">
      <p class="tools-muted">仅显示脱敏的调用摘要。通知已确认表示商城已接收，履约与资金结果需结合商城订单核对。</p>
      <div v-if="items.length" class="tools-table">
        <div class="call-row tools-header"><span>时间</span><span>操作</span><span>业务编号 / 请求编号</span><span>结果</span><span>耗时</span></div>
        <details v-for="item in items" :key="item.id" class="call-entry">
          <summary class="call-row">
            <time>{{ when(item.createdAt) }}</time><strong>{{ operations[item.operation] ?? item.operation }}<small v-if="item.testMode">测试</small></strong>
            <code>{{ item.outTradeNo ?? item.eventId ?? item.teamId ?? item.requestId }}</code>
            <span :class="item.succeeded?'ok':'bad'">{{ item.succeeded?'成功':'失败' }} · {{ item.code }}</span>
            <span>{{ item.elapsedMs }} ms</span>
          </summary>
          <div class="call-detail">
            <span>请求编号 <code>{{ item.requestId }}</code></span>
            <span v-if="item.relatedId">关联请求 <code>{{ item.relatedId }}</code></span>
            <span v-if="item.httpStatus">HTTP {{ item.httpStatus }}</span>
            <span v-if="item.attempt">投递序号 {{ item.attempt }}</span>
            <span v-if="item.orderId">拼团订单 <code>{{ item.orderId }}</code></span>
            <span v-if="item.teamId">组队编号 <code>{{ item.teamId }}</code></span>
            <span v-if="item.eventId">事件编号 <code>{{ item.eventId }}</code></span>
            <p v-if="!item.succeeded" class="bad">{{ callHint(item.code) }}</p>
            <RouterLink v-if="traceDestination(item)" class="tools-link" :to="traceDestination(item)!">追踪交易 <ArrowRight :size="14" /></RouterLink>
          </div>
        </details>
      </div>
      <p v-else class="tools-muted">没有符合当前条件的调用记录。</p>
    </template>
    <div v-if="before"><Button variant="secondary" :disabled="loading" @click="load(true)">加载更早记录</Button></div>
  </div>
</template>
