<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { CheckCircle2, CircleDashed, CircleAlert, Play, FlaskConical, ArrowRight } from 'lucide-vue-next'
import Button from '../ui/Button.vue'
import ConfigDialog from '../config/ConfigDialog.vue'
import { toolsApi, type Readiness, type ProbeResult, type SimulationStep } from '../../api/developer-tools'
import { callHint, operations, probeFields, readinessCount, scenarios, when } from './tools-model'
import { developerMallError } from './useCursorPage'

const props = defineProps<{ mallId: string; canConfigure:boolean; canReadLogs:boolean }>()
const emit = defineEmits<{ forbidden:[] }>()
const state = ref<Readiness>()
const loading = ref(false)
const problem = ref('')
const selected = ref('')
const fields = ref<Record<string,string>>({})
const result = ref<ProbeResult>()
const testing = ref(false)
const problemTest = ref('')
const sim = ref<string>(scenarios[0][0])
const simBusy = ref(false)
const simError = ref('')
const steps = ref<SimulationStep[]>([])
const currentScenario = computed(() => scenarios.find(entry => entry[0] === sim.value)!)
const progress = computed(() => readinessCount(state.value?.checks ?? []))
const active = new AbortController()
let lastFocus: HTMLElement | undefined

async function load() {
  if (loading.value) return
  problem.value = ''
  loading.value = true
  try { state.value = await toolsApi.readiness(props.mallId, active.signal) }
  catch (failure) { state.value=undefined; problem.value = explain(failure) }
  finally { loading.value = false }
}
function explain(failure:unknown) {
  if (!active.signal.aborted && (failure as { status?:number })?.status === 403) emit('forbidden')
  return developerMallError(failure,'请求失败，请检查服务状态后重试。')
}
function open(name:string, event:MouseEvent) {
  lastFocus = event.currentTarget as HTMLElement
  fields.value = {}
  result.value = undefined
  problemTest.value = ''
  selected.value = name
}
function close() {
  if (testing.value) return
  selected.value = ''
  fields.value = {}
  result.value = undefined
  lastFocus?.focus()
}
async function probe() {
  if (testing.value || !selected.value) return
  testing.value = true
  problemTest.value = ''
  result.value = undefined
  try {
    result.value = await toolsApi.probe(props.mallId,probeFields(selected.value,fields.value),active.signal)
    if (!active.signal.aborted) await load()
  } catch (failure) { problemTest.value = explain(failure) }
  finally { fields.value.sessionId = ''; testing.value = false }
}
async function simulate() {
  if (!state.value?.testApproved || !state.value.signingReady || simBusy.value) return
  simBusy.value = true
  steps.value = []
  simError.value = ''
  try {
    steps.value = await toolsApi.simulate(props.mallId,sim.value,active.signal)
  } catch(failure) { simError.value = explain(failure) }
  finally { simBusy.value = false }
}
onMounted(load)
onUnmounted(() => { active.abort(); fields.value = {}; result.value = undefined; steps.value = [] })
</script>

<template>
  <div class="dev-tools">
    <p v-if="loading && !state" role="status">正在读取接入检查…</p>
    <div v-if="problem" class="tools-actions"><p role="alert" class="form-error">{{ problem }}</p><Button variant="secondary" @click="load">重新读取</Button></div>
    <template v-if="state">
      <div class="tools-heading">
        <div><h2>接口检查</h2><p>用商城已配置的服务发起只读查询。通过表示响应符合协议，具体资格由商城判断。</p></div>
        <strong class="tools-count">必接查询已通过 {{ progress.passed }} / {{ progress.total }}</strong>
      </div>
      <div class="tools-actions">
        <span class="tools-state ok"><CheckCircle2 :size="15" /> 商城已登记</span>
        <span class="tools-state" :class="{ok:state.lastAuthenticatedAt}">
          <component :is="state.lastAuthenticatedAt ? CheckCircle2 : CircleDashed" :size="15" />
          {{ state.lastAuthenticatedAt ? '最近接口认证通过 ' + when(state.lastAuthenticatedAt) : '保留期内暂无接口认证记录' }}
        </span>
      </div>
      <div class="tools-table" aria-label="接口检查结果">
        <div class="tools-row tools-header"><span>商城服务</span><span>检查结果</span><span>最近测试</span><span>操作</span></div>
        <div v-for="item in state.checks" :key="item.operation" class="tools-row">
          <div><strong>{{ operations[item.operation] }}</strong><small v-if="!item.required">按需</small></div>
          <span class="tools-state" :class="{ok:item.configured && item.passed,bad:item.configured && item.passed===false}">
            <component :is="!item.configured || item.passed == null ? CircleDashed : item.passed ? CheckCircle2 : CircleAlert" :size="15" />
            {{ !item.configured ? '未配置' : item.passed == null ? '待测试' : item.passed ? '已通过' : '未通过' }}
          </span>
          <span class="tools-muted">{{ item.checkedAt ? when(item.checkedAt) : '暂无当前配置的测试' }}
            <span v-if="item.passed===false && item.code" class="bad"> · {{ item.code }}</span>
          </span>
          <div>
            <Button v-if="item.configured" variant="secondary" :disabled="loading" :aria-label="'测试'+operations[item.operation]" @click="open(item.operation,$event)">
              <Play :size="14" /> 测试
            </Button>
            <RouterLink v-else-if="canConfigure" class="tools-link" :to="{name:'developer-mall',params:{mallId}}">去配置</RouterLink>
            <span v-else class="tools-muted">请联系负责人</span>
          </div>
        </div>
      </div>
      <section class="simulation">
        <div class="tools-heading">
          <div><h2><FlaskConical :size="19" /> 模拟交易通知</h2><p>只投递合成事件至专用测试地址，不创建真实订单。请在测试端核对接收和防重结果。</p></div>
        </div>
        <div class="tools-actions">
          <span class="tools-state" :class="{ok:state.signingReady}"><component :is="state.signingReady ? CheckCircle2 : CircleDashed" :size="15" />{{ state.signingReady ? '签名密钥已启用' : '签名密钥待启用' }}</span>
          <span class="tools-state" :class="{ok:state.testApproved}"><component :is="state.testApproved ? CheckCircle2 : CircleDashed" :size="15" />{{ state.testApproved ? '测试地址已获准' : state.testConfigured ? '测试地址未获准' : '未登记测试地址' }}</span>
          <RouterLink v-if="canConfigure && !state.testApproved" class="tools-link" :to="{name:'developer-mall',params:{mallId},hash:'#test-target'}">管理测试地址 <ArrowRight :size="14" /></RouterLink>
        </div>
        <div class="simulation-run">
          <label class="field-label">选择场景
            <select v-model="sim" class="field-input" :disabled="simBusy" @change="steps=[];simError=''">
              <option v-for="s in scenarios" :key="s[0]" :value="s[0]">{{ s[1] }}</option>
            </select>
          </label>
          <Button :disabled="!state.testApproved || !state.signingReady || simBusy" @click="simulate">
            <Play :size="15" />{{ simBusy ? '发送中…' : '发送测试通知' }}
          </Button>
        </div>
        <p class="tools-muted">{{ currentScenario[2] }}</p>
        <p v-if="simError" class="form-error" role="alert">{{ simError }}</p>
        <div v-if="steps.length" aria-live="polite" class="tools-table">
          <div v-for="(step,i) in steps" :key="i" class="simulation-result">
            <div class="tools-actions">
              <strong>{{ i+1 }}. {{ operations[step.action] ?? step.action }}</strong>
              <span :class="step.code==='OK' ? 'ok':'bad'">{{ step.code==='OK' ? '接收端已确认' : step.code }}</span>
              <span>{{ step.httpStatus ? 'HTTP '+step.httpStatus+' · ' : '' }}{{ step.elapsedMs }} ms</span>
            </div>
            <code>{{ step.eventId }}</code>
            <p v-if="step.code!=='OK'" class="bad">{{ callHint(step.code) }}</p>
            <details><summary>查看合成订单</summary><code v-for="order in step.orders" :key="order">{{ order }}</code></details>
          </div>
        </div>
        <RouterLink v-if="canReadLogs" class="tools-link" :to="{name:'developer-mall',params:{mallId},query:{view:'logs',kind:'NOTIFY',test:'true'}}">查看测试通知记录 <ArrowRight :size="14" /></RouterLink>
      </section>
    </template>
  </div>
  <ConfigDialog v-if="selected" :title="operations[selected]+'测试'" :busy="testing" description="使用已配置的查询地址和凭证。请填写测试数据，结果仅展示必要的响应摘要。" @close="close">
    <form class="developer-dialog-form tools-probe" @submit.prevent="probe">
      <label v-if="selected!=='CUSTOMER'" class="field-label">店铺编号<input v-model="fields.shopId" required maxlength="128" class="field-input" autocomplete="off" /></label>
      <template v-if="selected==='SHOP_AUTH'">
        <label class="field-label">员工编号<input v-model="fields.operatorId" required maxlength="128" class="field-input" autocomplete="off" /></label>
        <label class="field-label">测试登录标识<input type="password" v-model="fields.sessionId" required maxlength="128" class="field-input" autocomplete="new-password" /></label>
      </template>
      <label v-if="selected==='SKU_SEARCH'" class="field-label">关键词（可选）<input v-model="fields.keyword" maxlength="64" class="field-input" /></label>
      <label v-if="selected==='SKU_VERIFY'" class="field-label">SKU 编号<input v-model="fields.skuId" required maxlength="32" pattern="[A-Za-z0-9][A-Za-z0-9._\-]{0,31}" class="field-input" /></label>
      <label v-if="selected==='CUSTOMER'" class="field-label">测试用户编号<input v-model="fields.userId" required maxlength="32" class="field-input" autocomplete="off" /></label>
      <p v-if="problemTest" role="alert" class="form-error">{{ problemTest }}</p>
      <div v-if="result" class="tools-probe-result" role="status">
        <strong :class="result.passed ? 'ok':'bad'">{{ result.passed ? '检查通过':'检查未通过' }}</strong>
        <span>{{ result.httpStatus ? 'HTTP '+result.httpStatus+' · ' : '' }}{{ result.code }} · {{ result.elapsedMs }} ms</span>
        <p>{{ result.passed ? result.summary : callHint(result.code) }}</p>
        <code>请求编号 {{ result.requestId }}</code>
        <details>
          <summary>请求摘要（已脱敏）</summary>
          <p>{{ selected==='CUSTOMER' ? 'GET · userId' : 'POST · ' + Object.keys(probeFields(selected,fields)).filter(k => k!=='operation').join('、') }}</p>
          <p>只显示入参名称，不显示用户、员工或登录标识的值。</p>
        </details>
      </div>
      <div class="developer-dialog-actions"><Button variant="secondary" :disabled="testing" @click="close">关闭</Button><Button type="submit" :disabled="testing">{{ testing ? '查询中…' : '发起测试' }}</Button></div>
    </form>
  </ConfigDialog>
</template>
