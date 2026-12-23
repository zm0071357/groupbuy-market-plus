package groupbuy.market.plus.domain.activity.service.admin;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityVO;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO.PlayType;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO.Tier;
import groupbuy.market.plus.domain.activity.model.valobj.DiscountTypeEnum;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.service.discount.DisCountService;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 使用已有五种优惠计算器计算大促档位，并校验整份商品报价。 */
@Service
public class CampaignProductPricing {
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");
    private static final Set<String> STRATEGIES = Set.of("ZJ", "MJ", "ZK", "MZK", "N");
    private static final Set<String> THRESHOLD_STRATEGIES = Set.of("MJ", "MZK");
    private static final Set<String> RATE_STRATEGIES = Set.of("ZK", "MZK");

    @Resource
    private Map<String, DisCountService> disCountServiceMap;

    /** 校验玩法与档位形状，规范化供发布时间幂等比对的参数。 */
    public CampaignProductOfferVO normalize(CampaignProductOfferVO offer) {
        if (offer == null || offer.playType() == null || offer.tiers() == null || offer.tiers().isEmpty()
                || offer.tiers().size() > 10 || (offer.playType() == PlayType.LADDER ? offer.tiers().size() < 2
                : offer.tiers().size() != 1)) {
            throw invalid("玩法与档位数量不匹配");
        }
        List<Tier> normalized = new ArrayList<>();
        for (int index = 0; index < offer.tiers().size(); index++) {
            Tier tier = offer.tiers().get(index);
            if (tier == null || tier.targetCount() == null || tier.strategy() == null
                    || !STRATEGIES.contains(tier.strategy())) {
                throw invalid("第 " + (index + 1) + " 档配置不完整或优惠方式无效");
            }
            boolean threshold = THRESHOLD_STRATEGIES.contains(tier.strategy());
            boolean rate = RATE_STRATEGIES.contains(tier.strategy());
            boolean peopleValid = offer.playType() == PlayType.SKIP_GROUP ? tier.targetCount() == 1
                    : tier.targetCount() >= 2 && tier.targetCount() <= 10000;
            if (!peopleValid || !validDecimal(tier.value(), rate ? 6 : 2)
                    || rate && tier.value().compareTo(BigDecimal.ONE) >= 0
                    || threshold && !validDecimal(tier.threshold(), 2) || !threshold && tier.threshold() != null) {
                throw invalid("第 " + (index + 1) + " 档人数或优惠参数无效");
            }
            if (!GroupBuyTierVO.isValidMinimumRealPaidCount(tier.minimumRealPaidCount(), tier.targetCount())) {
                throw invalid("第 " + (index + 1) + " 档最低真实付款人数须至少为 2 且小于目标人数");
            }
            normalized.add(new Tier(tier.targetCount(), tier.strategy(), tier.value().stripTrailingZeros(),
                    tier.threshold() == null ? null : tier.threshold().stripTrailingZeros(), tier.minimumRealPaidCount()));
        }
        CustomerRuleVO supplied = offer.customerRule();
        CustomerRuleVO customerRule = ActivityDraftVO.resolveCustomerRule(offer.playType() == PlayType.OLD_BRINGS_NEW,
                supplied == null ? null : supplied.newCustomerDays(), supplied == null ? null : supplied.maxCompletedOrders());
        return new CampaignProductOfferVO(offer.playType(), normalized.stream()
                .sorted(Comparator.comparing(Tier::targetCount)).toList(), customerRule, offer.requiredAudienceTagId(),
                offer.requiredAudienceTagIds(), offer.audienceTagMatchMode());
    }

    /** 用当前原价计算固定档位价格。调用方在首次发布时持有商品行锁。 */
    public ActivityDraftVO price(ActivityOwnerVO owner, ActivityDraftVO draft, CampaignProductOfferVO offer,
                                 BigDecimal originalPrice) {
        List<GroupBuyTierVO> priced = new ArrayList<>();
        BigDecimal previousPrice = null;
        Integer previousTarget = null;
        for (int index = 0; index < offer.tiers().size(); index++) {
            Tier tier = offer.tiers().get(index);
            String label = "第 " + (index + 1) + " 档";
            if (tier.threshold() != null && tier.threshold().compareTo(originalPrice) > 0) {
                throw invalid(label + "未达到优惠门槛");
            }
            String expression = tier.threshold() == null ? tier.value().toPlainString()
                    : tier.threshold().toPlainString() + "," + tier.value().toPlainString();
            BigDecimal price = disCountServiceMap.get(tier.strategy()).calculate(null, originalPrice,
                    ActivityVO.GroupBuyDiscount.builder().discountType(DiscountTypeEnum.BASE)
                            .marketPlan(tier.strategy()).marketExpr(expression).build());
            if (price.compareTo(originalPrice) >= 0) {
                throw invalid(label + "拼团价须低于商品当前原价");
            }
            if (previousPrice != null && (previousPrice.compareTo(price) <= 0 || previousTarget.equals(tier.targetCount()))) {
                throw invalid(label + "人数须增加且拼团价须递减");
            }
            priced.add(new GroupBuyTierVO((long) index + 1, tier.targetCount(), price, null,
                    tier.minimumRealPaidCount()));
            previousPrice = price;
            previousTarget = tier.targetCount();
        }
        boolean skip = offer.playType() == PlayType.SKIP_GROUP;
        return new ActivityDraftVO(draft.name(), draft.goodsId(), draft.source(), draft.channel(), draft.startTime(),
                draft.endTime(), draft.validMinutes(), draft.userLimit(), skip ? List.of() : List.copyOf(priced), skip,
                skip ? priced.get(0).memberPrice() : null,
                offer.playType() == PlayType.OLD_BRINGS_NEW ? owner.getMerchantId() : null, offer.customerRule(),
                offer.requiredAudienceTagId(), offer.requiredAudienceTagIds(), offer.audienceTagMatchMode());
    }

    private boolean validDecimal(BigDecimal value, int scale) {
        return value != null && value.signum() > 0 && value.compareTo(MAX_AMOUNT) <= 0
                && value.stripTrailingZeros().scale() <= scale;
    }

    private AppException invalid(String info) {
        return new AppException(ResponseCodeEnum.E0036.getCode(), info);
    }
}
