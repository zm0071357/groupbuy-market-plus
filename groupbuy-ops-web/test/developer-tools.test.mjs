import test from 'node:test'
import assert from 'node:assert/strict'
import { readinessCount, traceKey, validTarget, probeFields, scenarios, callHint } from '../src/components/developer-malls/tools-model.ts'

test('可选资格不计入必接完成数，配置变化后未检查不能计入', () => {
  assert.deepEqual(readinessCount([{configured:true,required:true,passed:true},{configured:true,required:true,passed:null},
    {configured:false,required:true,passed:true},{configured:true,required:false,passed:true}]), { passed:1,total:3 })
})
test('只允许独立 HTTPS 测试路径，不允许正式目标或编码绕过', () => {
  assert.ok(validTarget('https://api.example.test/groupbuy/trade/test-notify'))
  for (const s of ['http://m.test/trade/test-notify','https://m.test/trade/notify','https://u@m.test/trade/test-notify',
    'https://m.test/%2e%2e/trade/test-notify','https://m.test/../trade/test-notify','https://m.test/test?x=/trade/test-notify']) {
    assert.equal(validTarget(s),false)
  }
})
test('查询只发送所选接口用到的字段，联调覆盖九个场景', () => {
  const data = probeFields('SKU_VERIFY',{shopId:'s',sessionId:'secret',userId:'u',skuId:'item'})
  assert.deepEqual(data,{operation:'SKU_VERIFY',shopId:'s',skuId:'item'})
  assert.equal(scenarios.length,9)
  assert.match(callHint('BAD_ACK'),/应答/)
})
test('交易追踪保留标识原值，拒绝超长与非法字符', () => {
  assert.ok(traceKey('MALL_TEAM:T-1'))
  assert.equal(traceKey(' user '),false)
  assert.equal(traceKey('a'.repeat(129)),false)
})
