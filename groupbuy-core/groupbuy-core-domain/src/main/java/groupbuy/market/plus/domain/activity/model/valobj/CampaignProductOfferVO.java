package groupbuy.market.plus.domain.activity.model.valobj;

import com.fasterxml.jackson.annotation.JsonInclude;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;

import java.math.BigDecimal;
import java.util.List;

/** 大促审核通过的玩法及各档优惠参数，发布时以商品当前原价计算。 */
public record CampaignProductOfferVO(PlayType playType, List<Tier> tiers, CustomerRuleVO customerRule,
                                     String requiredAudienceTagId, List<String> requiredAudienceTagIds,
                                     String audienceTagMatchMode) {
    /** 报价随发布请求保存，先统一历史单标签和多标签的值。 */
    public CampaignProductOfferVO {
        var audience = ActivityAudienceRuleVO.resolve(requiredAudienceTagId, requiredAudienceTagIds, audienceTagMatchMode);
        requiredAudienceTagId = audience.singleTagId();
        requiredAudienceTagIds = audience.tagIds();
        audienceTagMatchMode = audience.matchMode();
    }

    /** 保留使用历史单标签的调用形式。 */
    public CampaignProductOfferVO(PlayType playType, List<Tier> tiers, CustomerRuleVO customerRule,
                                  String requiredAudienceTagId) {
        this(playType, tiers, customerRule, requiredAudienceTagId, null, null);
    }

    /** 兼容不限定人群的报价。 */
    public CampaignProductOfferVO(PlayType playType, List<Tier> tiers, CustomerRuleVO customerRule) {
        this(playType, tiers, customerRule, null);
    }

    /** 兼容不带活动门槛的报价。 */
    public CampaignProductOfferVO(PlayType playType, List<Tier> tiers) {
        this(playType, tiers, null);
    }

    public enum PlayType { ORDINARY, LADDER, OLD_BRINGS_NEW, SKIP_GROUP }

    /** 金额单位为元，折扣值以 0 到 1 之间的小数表示。最低真实付款人数为空时关闭虚拟成团。 */
    public record Tier(Integer targetCount, String strategy, BigDecimal value, BigDecimal threshold,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Integer minimumRealPaidCount) {
        /** 兼容未启用虚拟成团的档位。 */
        public Tier(Integer targetCount, String strategy, BigDecimal value, BigDecimal threshold) {
            this(targetCount, strategy, value, threshold, null);
        }
    }
}
