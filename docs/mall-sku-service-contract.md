# 商城 SKU 搜索与复核接入

商城提供本店商品搜索与复核。团一团服务端按会话或已发布活动绑定的商城和店铺调用商城。请求里的 `externalShopId` 是商城的店铺编号，与交易接口的 `merchantId` 相同。团一团按 `mallId + merchantId` 隔离活动和交易。

## 配置

有接入配置权限的商城开发者在当前商城的 `GET/PUT /merchant/api/v1/developer-malls/{mallId}/sku-service` 管理商品服务。搜索使用 `searchUrl`、`searchBearerEnabled` 和 `searchCredential`，复核使用 `verifyUrl`、`verifyBearerEnabled` 和 `verifyCredential`。可先配置一个接口，更新时可省略另一接口的字段。读取返回两个地址、两个开关，以及 `searchCredentialConfigured`、`verifyCredentialConfigured` 两个凭证状态。全局或单项开启 Bearer 时，首次配置或修改该接口地址须提供新凭证。凭证为 32–512 个 Bearer 兼容字符。

两个地址须为部署已登记的完整 HTTPS 地址，最长 1024 字符，且无用户名、密码、查询串或片段。团一团只为启用了 Bearer 的请求发送对应接口的 `Authorization: Bearer <服务凭证>`。商城核验凭证和目标店铺的访问权限。两个接口都使用 HTTP POST 和 JSON。在商城替换地址或轮换凭证之前按上述入口更新配置。团一团通过 `GROUPBUY_SHOP_SKU_ALLOWED_URLS` 配置英文逗号分隔的完整地址，使用 `GROUPBUY_SHOP_SKU_ENCRYPTION_KEY` 配置 Base64 编码的 32 字节密钥。

## 搜索本店可选 SKU

请求发送至商城配置的 `searchUrl`。

```json
{
  "mallId": "mall-demo",
  "externalShopId": "qing-he",
  "keyword": "绿茶",
  "cursor": null,
  "limit": 20
}
```

`keyword` 可为空，最长 64 个字符。`cursor` 首次可为空，后续传入上一页返回值，最长 256 个字符。`limit` 为 1 到 100。商城按名称或 SKU 编号检索本店当前可售商品。成功时采用 HTTP 200，`code` 为 `0000`。

```json
{
  "code": "0000",
  "info": "成功",
  "data": {
    "items": [{
      "skuId": "TEA-001",
      "name": "绿茶",
      "specification": "双罐装",
      "imageUrl": "https://assets.mall.example/tea-001.webp",
      "originalPrice": "100.00",
      "status": "SELLABLE"
    }],
    "nextCursor": null
  }
}
```

没有匹配结果时返回 `items: []`。最后一页返回 `nextCursor: null`。同一页的 SKU 不重复。`skuId` 使用 1 到 32 个 ASCII 字符，首字符是英文字母或数字，后续可使用字母、数字、点、下划线及连字符。`name` 最长 128 个字符，`specification` 最长 128 个字符且可省略，`imageUrl` 为可选 HTTPS 展示地址。原价以元为单位，范围为 0.01 至 999999.99，最多两位小数，商城可返回 JSON 字符串或数字。

## 批量复核本店 SKU

请求发送至商城配置的 `verifyUrl`。排期复核按复核接口的有效 Bearer 设置发起，员工无需保持在线。每批复核一家店的 1 到 100 个不同 SKU。

```json
{
  "mallId": "mall-demo",
  "externalShopId": "qing-he",
  "skuIds": ["TEA-001", "TEA-002"]
}
```

```json
{
  "code": "0000",
  "info": "成功",
  "data": {
    "shopEligibility": "ACTIVE",
    "shopEligibilityChangedAt": "2026-12-21T09:00:00Z",
    "items": [
      {"skuId":"TEA-001","name":"绿茶","originalPrice":"105.00","status":"SELLABLE"},
      {"skuId":"TEA-002","status":"OFF_SHELF"}
    ],
    "allowedPlayTypes": ["ORDINARY", "LADDER", "OLD_BRINGS_NEW", "SKIP_GROUP"],
    "minimumDiscountRatio": "0.60",
    "maximumDiscountAmount": "50.00"
  }
}
```

- `shopEligibility` 为 `ACTIVE` 或 `SUSPENDED`。商城必须同时返回最近一次资格状态变化的 UTC 时间 `shopEligibilityChangedAt`。状态未发生变化时保持时间不变。没有历史状态变更时使用初始资格有效时间。该字段用于判断店铺恢复时是否已经错过原定开场。
- `SELLABLE` 必须包含当前商品名称和原价。下架、不存在或归属不符分别返回 `OFF_SHELF`、`NOT_FOUND`、`OUT_OF_SCOPE`，这些结果仅需提供 SKU 编号和状态。
- 单个 SKU 暂时无法查询可返回 `RETRY`。漏回请求中的 SKU 也视为待重试。重复 SKU 或返回请求外的 SKU 是协议错误。商城服务整体超时、拒绝或响应不符合契约时，团一团返回 `SHOP_SKU_SERVICE_UNAVAILABLE`，排期在活动结束前可继续复核。
- `allowedPlayTypes` 缺省或为 `null` 表示商城未额外限制，空数组表示商城不开放任何玩法。最小实付比例 `minimumDiscountRatio` 取 0 到 1，最大优惠 `maximumDiscountAmount` 以元为单位，最多两位小数。两字段均可省略。团一团还会应用平台侧规则。
- 商家确认保存时，团一团按商城返回的原价校验优惠，保留商家最后一次成功保存的价格。开场复核关注店铺资格、SKU 归属和可售状态。活动按已保存的价格生效，已锁单订单沿用锁单金额。
