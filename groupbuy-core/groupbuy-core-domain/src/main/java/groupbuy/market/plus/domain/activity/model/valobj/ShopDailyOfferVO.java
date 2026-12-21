package groupbuy.market.plus.domain.activity.model.valobj;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 已由店铺确认的单 SKU 活动报价，金额单位为元。 */
public record ShopDailyOfferVO(String skuId, String goodsName, BigDecimal originalPrice, String name, String playType,
                               Instant startTime, Instant endTime, Integer validMinutes, Integer userLimit,
                               List<Tier> tiers, BigDecimal skipGroupPrice) {
    /** 每档保存最终成团人数、团员价和可选团长价。 */
    public record Tier(Integer targetCount, BigDecimal memberPrice, BigDecimal leaderPrice) {}
}
