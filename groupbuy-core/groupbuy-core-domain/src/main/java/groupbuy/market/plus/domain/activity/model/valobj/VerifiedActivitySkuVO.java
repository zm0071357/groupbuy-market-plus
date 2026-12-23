package groupbuy.market.plus.domain.activity.model.valobj;

import java.math.BigDecimal;

/** 商城复核确认的可售 SKU，用于普通拼团发布。原价以元为单位。 */
public record VerifiedActivitySkuVO(String name, BigDecimal originalPrice) {}
