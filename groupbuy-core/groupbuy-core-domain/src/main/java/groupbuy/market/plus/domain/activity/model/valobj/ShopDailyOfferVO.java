package groupbuy.market.plus.domain.activity.model.valobj;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 已由店铺确认的单 SKU 活动报价，金额单位为元。 */
public record ShopDailyOfferVO(String skuId, String goodsName, BigDecimal originalPrice, String name, String playType,
                               Instant startTime, Instant endTime, Integer validMinutes, Integer userLimit,
                               List<Tier> tiers, BigDecimal skipGroupPrice, Integer customerNewDays,
                               Integer customerMaxCompletedOrders, String requiredAudienceTagId,
                               List<String> requiredAudienceTagIds, String audienceTagMatchMode) {
    /** 兼容已携带单标签的店铺报价。 */
    public ShopDailyOfferVO(String skuId, String goodsName, BigDecimal originalPrice, String name, String playType,
                            Instant startTime, Instant endTime, Integer validMinutes, Integer userLimit,
                            List<Tier> tiers, BigDecimal skipGroupPrice, Integer customerNewDays,
                            Integer customerMaxCompletedOrders, String requiredAudienceTagId) {
        this(skuId, goodsName, originalPrice, name, playType, startTime, endTime, validMinutes, userLimit,
                tiers, skipGroupPrice, customerNewDays, customerMaxCompletedOrders, requiredAudienceTagId, null, null);
    }

    /** 兼容不限定人群的店铺报价。 */
    public ShopDailyOfferVO(String skuId, String goodsName, BigDecimal originalPrice, String name, String playType,
                            Instant startTime, Instant endTime, Integer validMinutes, Integer userLimit,
                            List<Tier> tiers, BigDecimal skipGroupPrice, Integer customerNewDays,
                            Integer customerMaxCompletedOrders) {
        this(skuId, goodsName, originalPrice, name, playType, startTime, endTime, validMinutes, userLimit,
                tiers, skipGroupPrice, customerNewDays, customerMaxCompletedOrders, null);
    }

    /** 未携带活动门槛的调用沿用默认参数。 */
    public ShopDailyOfferVO(String skuId, String goodsName, BigDecimal originalPrice, String name, String playType,
                            Instant startTime, Instant endTime, Integer validMinutes, Integer userLimit,
                            List<Tier> tiers, BigDecimal skipGroupPrice) {
        this(skuId, goodsName, originalPrice, name, playType, startTime, endTime, validMinutes, userLimit,
                tiers, skipGroupPrice, null, null);
    }

    /** 每档保存目标人数、最终价格及虚拟成团门槛，门槛为空时关闭。 */
    public record Tier(Integer targetCount, BigDecimal memberPrice, BigDecimal leaderPrice,
                       Integer minimumRealPaidCount) {
        /** 兼容未启用虚拟成团的档位。 */
        public Tier(Integer targetCount, BigDecimal memberPrice, BigDecimal leaderPrice) {
            this(targetCount, memberPrice, leaderPrice, null);
        }
    }
}
