import type { ServiceCheck } from '../../api/developer-tools'

export const operations: Record<string,string> = {
  TRIAL:'活动试算', LOCK:'开团 / 参团锁单', PAYMENT:'支付确认', REFUND:'拼团退单', REFUND_RESULT:'退款回报',
  ORDER:'订单补查', TEAM:'组队进度', INVITE:'生成邀请码', BALANCE:'免拼余额', SKIP:'使用免拼', SSO:'授权跳转', TAGS:'人群标签',
  SHOP_AUTH:'店铺授权核验', SHOP_PROFILE:'店铺资料', SKU_SEARCH:'SKU 搜索', SKU_VERIFY:'SKU 复核', CUSTOMER:'用户资格',
  TEST_NOTIFY:'测试通知', ORDER_CLOSE:'余单关单通知', TEAM_NOTIFY:'整团通知',
  TEAM_COMPLETED:'成团成功', TEAM_TIMEOUT:'组队超时', VIRTUAL_COMPLETED:'虚拟成团', ORDER_CLOSE_REQUIRED:'余单关单',
  ORDER_REFUNDED:'订单已退', LATE_PAYMENT_REFUND:'迟到付款退款', LEADER_REFUND:'团长退单', LEADER_TRANSFER:'团长转移',
}
export const traceTypes: Record<string,string> = { OUT_TRADE_NO:'商城订单号', ORDER_ID:'拼团订单号', TEAM_ID:'组队编号', EVENT_ID:'事件编号' }
export const scenarios = [
  ['TEAM_SUCCESS','两人正常成团','核对两笔模拟订单进入履约清单。'],
  ['TEAM_TIMEOUT','拼团超时','模拟一笔已付、一笔未付，分别核对退款与关单分支。'],
  ['REPEAT_SUCCESS','重复成团通知','相同事件连续发送两次，检查测试接收端是否只登记一次履约。'],
  ['REPEAT_TIMEOUT','重复超时通知','相同事件连续发送两次，检查测试接收端是否只登记一次退款。'],
  ['LATE_PAYMENT','延迟支付','模拟订单先关单、后收到付款的退款处理。'],
  ['LEADER_REFUND','团长主动退单','依次通知团长退单和剩余成员接任。'],
  ['VIRTUAL','虚拟成团','先发送真实付款清单，再发送未纳入履约的余单。'],
  ['AFTER_REFUND','成团后退单','模拟成团后其中一笔订单退单。'],
  ['OUT_OF_ORDER','通知乱序','先发送退单，再发送成团清单，检查已退款订单不会履约。'],
] as const

export function readinessCount(checks: ServiceCheck[]) {
  const required = checks.filter(item => item.required)
  return { total: required.length, passed: required.filter(item => item.configured && item.passed).length }
}
export function validTarget(url: string) {
  if (url.length > 1024 || !/^https:\/\/[A-Za-z0-9.\[\]:-]+(?:\/[A-Za-z0-9._-]+)*\/trade\/test-notify$/.test(url)
    || /\/(?:\.|\.\.)\//.test(url)) return false
  try { const parsed = new URL(url); return Boolean(parsed.hostname) && parsed.port !== '0' } catch { return false }
}
export function probeFields(op: string, state: Record<string,string>) {
  switch (op) {
    case 'SHOP_AUTH': return { operation:op, shopId:state.shopId, operatorId:state.operatorId, sessionId:state.sessionId }
    case 'SHOP_PROFILE': return { operation:op, shopId:state.shopId }
    case 'SKU_SEARCH': return { operation:op, shopId:state.shopId, keyword:state.keyword }
    case 'SKU_VERIFY': return { operation:op, shopId:state.shopId, skuId:state.skuId }
    case 'CUSTOMER': return { operation:op, userId:state.userId }
    default: throw new Error('未知的联调操作')
  }
}
export function traceKey(key: string) { return /^[A-Za-z0-9][A-Za-z0-9.:_-]{0,127}$/.test(key) }
export function callHint(code: string) {
  const reasons: Record<string,string> = {
    BAD_ACK:'响应已返回，但应答内容不正确。请检查是否被统一响应包装。',
    KEY_UNAVAILABLE:'签名密钥不可用，请核对启用状态。', TIMEOUT:'请求超时，请核对接收端耗时。',
    HTTP_401:'认证失败，请检查服务凭证或通知签名。', HTTP_403:'访问被拒，请核对访问范围。',
    HTTP_404:'地址不存在，请检查路由与网关转发。', INVALID_RESPONSE:'请核对响应结构和必填字段。',
    NETWORK_ERROR:'连接失败，请核对网络和证书。', NOT_AVAILABLE:'请检查地址、允许列表和服务状态。',
    E0031:'订单仍在处理，请使用原单号补查。', E0051:'商城订单号已被其他下单意图占用。',
    E0058:'不符合活动人群要求。', E0059:'资格暂时无法确认，请检查商城查询服务。', '0002':'请核对必填字段和格式。',
  }
  return reasons[code] || '请结合请求编号和结果码核对服务记录。'
}
export function when(value: string | null) {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12:false }) : '—'
}
