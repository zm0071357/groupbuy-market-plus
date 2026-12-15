package groupbuy.market.plus.domain.activity.model.valobj;

import java.math.BigDecimal;
import java.util.List;

/** 大促审核通过的玩法及各档优惠参数，发布时以商品当前原价计算。 */
public record CampaignProductOfferVO(PlayType playType, List<Tier> tiers) {
    public enum PlayType { ORDINARY, LADDER, OLD_BRINGS_NEW, SKIP_GROUP }

    /** 金额单位为元，折扣值以 0 到 1 之间的小数表示。 */
    public record Tier(Integer targetCount, String strategy, BigDecimal value, BigDecimal threshold) {}
}
