import { createHmac, timingSafeEqual } from 'node:crypto'

// 在商城服务端使用。rawBody 是解析前的 Buffer，headers 是 Node.js 小写请求头。
// secrets 仅从当前商城的安全配置读取，轮换期间可同时提供新旧 Base64 密钥。
export function verifyNotification(rawBody, headers, secrets, mallId, windowSeconds) {
  const time = headers['x-groupbuy-timestamp']
  const id = headers['x-groupbuy-event-id']
  const hex = headers['x-groupbuy-signature']
  if (!Buffer.isBuffer(rawBody) || !Array.isArray(secrets)) return null
  if (typeof mallId !== 'string' || !mallId || typeof id !== 'string' || !id) return null
  if (typeof time !== 'string' || !/^\d{1,12}$/.test(time)) return null
  if (typeof hex !== 'string' || !/^[0-9a-f]{64}$/.test(hex)) return null
  if (!Number.isSafeInteger(windowSeconds) || windowSeconds <= 0) return null
  if (Math.abs(Math.floor(Date.now() / 1000) - Number(time)) > windowSeconds) return null

  const received = Buffer.from(hex, 'hex')
  const verified = secrets.some(secret => {
    if (typeof secret !== 'string') return false
    const key = Buffer.from(secret, 'base64')
    if (key.length < 32) return false
    const expected = createHmac('sha256', key)
      .update(time + '\n', 'utf8').update(rawBody).digest()
    return timingSafeEqual(expected, received)
  })
  if (!verified) return null
  try {
    const event = JSON.parse(rawBody.toString('utf8'))
    return event?.eventId === id && event.mallId === mallId ? event : null
  } catch {
    return null
  }
}
