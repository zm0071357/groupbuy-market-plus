import test from 'node:test'
import assert from 'node:assert/strict'
import { createHmac, randomBytes } from 'node:crypto'
import { tradeEndpoints } from '../src/views/portal/trade-examples.ts'
import { verifyNotification } from '../src/views/portal/verify-notification.mjs'

test('支付确认示例沿用原单，只传原始支付时间，不传实收金额', () => {
  const example = path => tradeEndpoints.find(item => item.path === path)
  const lock = example('/trade/lock_order')
  const payment = example('/trade/settle_order')
  assert.equal(lock.result.payPrice, 89)
  assert.equal(payment.request.outTradeNo, lock.request.outTradeNo)
  assert.deepEqual(Object.keys(payment.request).sort(), ['merchantId', 'outTradeNo', 'outTradeNoPayTime', 'userId'])
  assert.equal(example('/trade/refund_result').request.status, 'SUCCEEDED')
})

test('商城验签支持新旧密钥过渡并校验原文、时间窗口、事件编号和商城归属', () => {
  const old = randomBytes(32).toString('base64')
  const current = randomBytes(32).toString('base64')
  const body = Buffer.from('{ "mallId":"1000000001", "eventId":"event-one", "name":"茶" }')
  const timestamp = String(Math.floor(Date.now() / 1000))
  const headers = {
    'x-groupbuy-event-id': 'event-one',
    'x-groupbuy-timestamp': timestamp,
    'x-groupbuy-signature': createHmac('sha256', Buffer.from(old, 'base64')).update(timestamp + '\n').update(body).digest('hex'),
  }
  const check = (raw, h, keys, mall = '1000000001') => verifyNotification(raw, h, keys, mall, 300)
  assert.equal(check(body, headers, [current, old]).eventId, 'event-one')
  assert.equal(check(body, headers, [current]), null)
  assert.equal(check(Buffer.from(JSON.stringify(JSON.parse(body))), headers, [old]), null)
  assert.equal(check(body, { ...headers, 'x-groupbuy-event-id': 'other' }, [old]), null)
  assert.equal(check(body, { ...headers, 'x-groupbuy-signature': 'bad' }, [old]), null)
  assert.equal(check(body, headers, [old], 'other'), null)
  const earlier = String(Number(timestamp) - 3600)
  const stale = { ...headers, 'x-groupbuy-timestamp': earlier,
    'x-groupbuy-signature': createHmac('sha256', Buffer.from(old, 'base64')).update(earlier + '\n').update(body).digest('hex') }
  assert.equal(check(body, stale, [old]), null)
})
