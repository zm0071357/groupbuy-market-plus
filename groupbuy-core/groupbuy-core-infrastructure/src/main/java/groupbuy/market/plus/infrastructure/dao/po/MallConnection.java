package groupbuy.market.plus.infrastructure.dao.po;

/** 商城接入配置表的读取模型。 */
public record MallConnection(String mallId, String name, boolean enabled, String callbackUrl,
                             String scope, String notifyType, String tradeCallbackUrl, String mqExchange, String mqRoutingKey,
                             Long ownerAccountId) {
}
