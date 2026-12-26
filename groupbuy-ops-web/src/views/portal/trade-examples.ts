// 所有交易示例沿用同一店铺和订单，响应仅列出当前步骤要读取的字段。
const merchantId = 'qinghe-01'
const userId = 'user-1001'
const goodsId = 'TEA-001'
const outTradeNo = 'mall-order-001'
const teamId = 'TEAM123'
const orderId = 'ORDER123'
const activityId = 100123
const order = { merchantId, userId, outTradeNo }
const buyer = { merchantId, userId, goodsId }
const callbackUrl = 'https://mall.example.com/webhooks/groupbuy'

export const tradeEndpoints = [
  {
    method: 'POST', path: '/index/calc', title: '商品页试算',
    detail: '传入店铺、当前用户和商品编号。使用返回的活动编号和档位展示团价。没有可加入的团时，组队列表为空。查询失败可重试。',
    request: buyer,
    result: { activityId, goods: { goodsId, originalPrice: 99 }, tiers: [{ tierId: 101, targetCount: 2, memberPrice: 89, leaderPrice: 89 }], teamList: [] },
  },
  {
    method: 'POST', path: '/trade/lock_order', title: '开团或参团锁单',
    detail: '必传店铺、用户、商品、活动和商城订单号。普通单档团开团可省略 tierId，多档时使用试算返回的档位。开团提供回调地址，参团传 teamId 或 inviteId。仅为仍可支付的订单创建支付。',
    request: { ...buyer, activityId, outTradeNo, teamResultCallbackUrl: callbackUrl },
    result: { teamId, orderId, originalPrice: 99, deductionPrice: 10, payPrice: 89, tradeOrderStatus: 0, isHeader: 1 },
  },
  {
    method: 'POST', path: '/trade/settle_order', title: '支付确认',
    detail: '先核实渠道收款，再传店铺、用户、原单号和渠道记录的原始付款时间。无需传金额。同一付款重复上报只计一次。isComplete 表示此次请求促成成团，当前状态看 teamStatus。',
    request: { ...order, outTradeNoPayTime: '2027-01-01T10:00:20.000+08:00' },
    result: { outTradeNo, teamId, orderStatus: 1, teamStatus: 0, isComplete: false, refundRequired: false },
  },
  {
    method: 'GET', path: '/trade/orders/{outTradeNo}', title: '订单补查',
    detail: '请求超时、通知未到或退款状态未知时，用原商城订单号及店铺编号补查。核对订单、组队和退款状态后再继续处理，避免重复收款或发货。',
    request: `/trade/orders/${outTradeNo}?merchantId=${merchantId}`,
    result: { outTradeNo, orderId, teamId, activityId, orderStatus: 4, teamStatus: 1, payPrice: 89 },
  },
  {
    method: 'POST', path: '/trade/refund_order', title: '拼团退单',
    detail: '传入原店铺、用户和商城订单号。检查 refundCode，success 表示退单成功，repeat 表示重复。商城按本地实际支付情况关单或退款。结果未知先补查。',
    request: order, result: { outTradeNo, teamId, orderId, refundCode: 'success', refundInfo: '成功' },
  },
  {
    method: 'POST', path: '/trade/refund_result', title: '回报整单退款成功',
    detail: '已退单订单整单退款成功后，传店铺、原单号、SUCCEEDED、商城退款单号和带时区的完成时间。原结果可重复提交。部分退款、退款处理中不回报成功。持有历史退款请求号时同时传 refundRequestId。',
    request: { merchantId, outTradeNo, status: 'SUCCEEDED', outRefundNo: 'refund-001', completedAt: '2027-01-01T10:30:00+08:00' },
    result: null,
  },
  {
    method: 'POST', path: '/trade/team_progress/{teamId}', title: '查询组队',
    detail: '路径传组队编号，查询参数传店铺编号，无需请求体。lockCount 是锁单数，completeCount 是付款确认数。可重复查询。',
    request: `/trade/team_progress/${teamId}?merchantId=${merchantId}`, result: { status: 0, targetCount: 2, completeCount: 1, lockCount: 1 },
  },
  {
    method: 'POST', path: '/trade/invite', title: '生成邀请码',
    detail: '传店铺、团内成员的原始用户编号和组队编号。同一成员在同一团重复获取时复用有效邀请码，组队结束后不能再参团。',
    request: { merchantId, userId, teamId }, result: { inviteUserId: userId, teamId, inviteId: 'INVITE123' },
  },
  {
    method: 'GET', path: '/trade/skip_group/balance', title: '查询免拼机会',
    detail: '查询参数传用户编号。依次返回商城开关、获取门槛、可用次数和距下次获得机会所需的订单数。可重复查询。',
    request: `/trade/skip_group/balance?userId=${userId}`, result: { enabled: true, threshold: 3, available: 1, ordersUntilNext: 3 },
  },
  {
    method: 'POST', path: '/trade/skip_group', title: '付款后免拼',
    detail: '普通团仅团长一人锁单且已付款时，在组队有效期内传入店铺、用户和原商城订单号。沿用原商品价，成功后重复同一请求不会再次扣减。阶梯团和老带新不支持。',
    request: order, result: { teamId, orderStatus: 4 },
  },
]

const sku = { skuId: goodsId, name: '清和茶礼', originalPrice: 99, status: 'SELLABLE' }
const shop = { mallId: '1000000001', externalShopId: merchantId }
const operator = { operatorId: 'staff-01', mallSessionId: 'session-001' }
export const serviceExamples = [
  {
    title: '店铺授权核验', request: { ...shop, ...operator },
    result: { decision: 'ALLOWED', permission: 'MANAGE', permissionVersion: '1', shopEligibility: 'ACTIVE', shopEligibilityVersion: '1', shopName: '清和茶铺' },
  },
  {
    title: '商城运营授权核验', request: { mallId: shop.mallId, ...operator, scope: 'MALL_OPERATIONS' },
    result: { decision: 'ALLOWED', permissionVersion: '1' },
  },
  {
    title: '店铺资料查询', request: { mallId: shop.mallId, externalShopIds: [merchantId] },
    result: { items: [{ externalShopId: merchantId, shopName: '清和茶铺', shopEligibility: 'ACTIVE' }] },
  },
  {
    title: 'SKU 搜索', request: { ...shop, keyword: '茶', limit: 20, cursor: null },
    result: { items: [sku], nextCursor: null },
  },
  {
    title: 'SKU 复核', request: { ...shop, skuIds: [goodsId] },
    result: { shopEligibility: 'ACTIVE', shopEligibilityChangedAt: '2026-12-01T00:00:00Z', items: [sku] },
  },
]
