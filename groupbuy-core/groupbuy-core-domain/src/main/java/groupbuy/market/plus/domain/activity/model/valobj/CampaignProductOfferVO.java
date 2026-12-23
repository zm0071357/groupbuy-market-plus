package groupbuy.market.plus.domain.activity.model.valobj;

import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;

import java.math.BigDecimal;
import java.util.List;

/** 大促审核通过的玩法及各档优惠参数，发布时以商品当前原价计算。 */
public record CampaignProductOfferVO(PlayType playType, List<Tier> tiers, CustomerRuleVO customerRule) {
    /** 兼容不带活动门槛的报价。 */
    public CampaignProductOfferVO(PlayType playType, List<Tier> tiers) {
        this(playType, tiers, null);
    }

    public enum PlayType { ORDINARY, LADDER, OLD_BRINGS_NEW, SKIP_GROUP }

    /** 金额单位为元，折扣值以 0 到 1 之间的小数表示。 */
    public record Tier(Integer targetCount, String strategy, BigDecimal value, BigDecimal threshold) {}
}
