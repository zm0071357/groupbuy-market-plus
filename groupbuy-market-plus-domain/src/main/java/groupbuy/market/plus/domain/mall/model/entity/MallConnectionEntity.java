package groupbuy.market.plus.domain.mall.model.entity;

/** 商城接入配置。回调地址为已登记的 HTTPS 地址。 */
public record MallConnectionEntity(String mallId, String name, boolean enabled, String callbackUrl) {
}
