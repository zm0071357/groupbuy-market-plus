import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { standardAddresses, buildDraft, credentialError } from '../src/components/developer-malls/standard-endpoints.ts'

const paths = JSON.parse(readFileSync(new URL('../../contracts/groupbuy/v1/paths.json', import.meta.url)))
test('标准地址保留网关前缀，拒绝不安全的基础地址和超长路径', () => {
  assert.deepEqual(standardAddresses(paths.base), paths.expected)
  for (const url of [...paths.invalid, paths.base + 'x'.repeat(1024)]) assert.equal(standardAddresses(url), null)
})

test('预览不包含令牌，未勾选用户资格不提交该项，新地址不沿用已有凭证', () => {
  const items = Object.keys(paths.paths).filter(k => k !== 'trade-notify').map(endpoint => ({
    endpoint, currentUrl: paths.expected[endpoint], bearerEnabled: false, credentialConfigured: true,
  }))
  const snapshot = { revision:'7', items, globalEnabled:true }
  const draft = buildDraft(snapshot, paths.base, false, false, {}, {})
  assert.equal(draft.endpoints['shop-auth'].credentialAction, 'AUTO')
  assert.equal(Object.keys(draft.endpoints).length, 4)
  assert.equal('credentials' in draft, false)
  assert.equal(buildDraft(snapshot,'https://new.example.com/',true,false,{},{}).endpoints['customer-eligibility'].credentialAction,'REPLACE')
  assert.equal(buildDraft(snapshot,paths.base,true,false,{}, {'sku-search':true}).endpoints['sku-search'].credentialAction,'REPLACE')
  assert.ok(credentialError('x'))
  assert.equal(credentialError('z'.repeat(32)),'')
})
