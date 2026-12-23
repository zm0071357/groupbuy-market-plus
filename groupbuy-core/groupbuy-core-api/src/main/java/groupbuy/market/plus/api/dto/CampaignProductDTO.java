package groupbuy.market.plus.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 大促商品试算与发布的管理接口对象。 */
public final class CampaignProductDTO {
    private CampaignProductDTO() {}

    /** 商品按商城和店铺归属，使用带时区的时间，单团有效期单位为分钟。 */
    public record Product(String mallId, String merchantId, String goodsId, String name, Instant startTime,
                          Instant endTime, Integer targetCount, BigDecimal memberPrice, Integer validMinutes,
                          PlayType playType, List<OfferTier> tiers, Integer customerNewDays,
                          Integer customerMaxCompletedOrders, String requiredAudienceTagId,
                          List<String> requiredAudienceTagIds, String audienceTagMatchMode) {
        /** 兼容不传门槛的玩法报价。 */
        public Product(String mallId, String merchantId, String goodsId, String name, Instant startTime,
                       Instant endTime, Integer targetCount, BigDecimal memberPrice, Integer validMinutes,
                       PlayType playType, List<OfferTier> tiers) {
            this(mallId, merchantId, goodsId, name, startTime, endTime, targetCount, memberPrice, validMinutes,
                    playType, tiers, null, null, null, null, null);
        }

        /** 保留原有普通团报价构造方式。 */
        public Product(String mallId, String merchantId, String goodsId, String name, Instant startTime,
                       Instant endTime, Integer targetCount, BigDecimal memberPrice, Integer validMinutes) {
            this(mallId, merchantId, goodsId, name, startTime, endTime, targetCount, memberPrice, validMinutes,
                    null, null);
        }
    }

    /** 第二批大促使用的拼团玩法。 */
    public enum PlayType { ORDINARY, LADDER, OLD_BRINGS_NEW, SKIP_GROUP }

    /** 金额单位为元，折扣以 0 到 1 之间的小数传递。最低真实付款人数为空时关闭虚拟成团。 */
    public record OfferTier(Integer targetCount, String strategy, BigDecimal value, BigDecimal threshold,
                            Integer minimumRealPaidCount) {
        /** 兼容未启用虚拟成团的档位。 */
        public OfferTier(Integer targetCount, String strategy, BigDecimal value, BigDecimal threshold) {
            this(targetCount, strategy, value, threshold, null);
        }
    }

    /** 店铺可报名的商品。 */
    public record CatalogProduct(long id, String goodsId, String name, BigDecimal originalPrice) {}

    /** 已发布的核心活动编号，使用同一个报名编号重试时保持稳定。 */
    public record Published(long activityId) {}
}
