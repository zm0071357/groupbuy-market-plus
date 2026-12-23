import assert from 'node:assert/strict'
import test from 'node:test'
import {
  createEndpointDraft,
  requiresEndpointCredential,
  validateEndpointConfiguration,
} from '../src/components/developer-malls/endpoint-configuration.ts'

const searchUrl = 'https://shop.example.com/sku/search'
const otherUrl = 'https://shop.example.com/sku/search/v2'
const storedConfig = { url: searchUrl, bearerEnabled: true, credentialConfigured: true }

test('首次配置默认关闭 Bearer 并可只保存地址', () => {
  const draft = createEndpointDraft()
  draft.url = searchUrl
  assert.equal(draft.bearerEnabled, false)
  assert.equal(validateEndpointConfiguration(draft, undefined, false, 'SKU 搜索地址'), '')
})

test('全局开启后，新地址要求填写独立的服务凭证', () => {
  const draft = { ...createEndpointDraft(), url: searchUrl }
  assert.equal(requiresEndpointCredential(draft, undefined, true), true)
  assert.match(validateEndpointConfiguration(draft, undefined, true, 'SKU 搜索地址'), /服务凭证/)
  draft.credential = 'a'.repeat(32)
  assert.equal(validateEndpointConfiguration(draft, undefined, true, 'SKU 搜索地址'), '')
  assert.equal(draft.bearerEnabled, false)
})

test('同一地址可沿用历史凭证，更换地址时仅校验该项', () => {
  const draft = createEndpointDraft(storedConfig)
  assert.equal(requiresEndpointCredential(draft, storedConfig, false), false)
  draft.url = otherUrl
  assert.equal(requiresEndpointCredential(draft, storedConfig, false), true)
  draft.bearerEnabled = false
  assert.equal(validateEndpointConfiguration(draft, storedConfig, false, 'SKU 搜索地址'), '')
})

test('关闭 Bearer 后可选填凭证，已填写的凭证仍需符合格式', () => {
  const draft = { ...createEndpointDraft(), url: searchUrl, credential: 'bad credential' }
  assert.match(validateEndpointConfiguration(draft, undefined, false, 'SKU 搜索地址'), /Bearer/)
})
