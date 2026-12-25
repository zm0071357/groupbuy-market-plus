package groupbuy.ops.domain.activity.campaign.service;

import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import groupbuy.ops.domain.activity.model.valobj.ActivityCustomerRule;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** 校验商城允许的活动玩法及店铺提交的策略参数。 */
public final class CampaignRules {
    private CampaignRules() {}

    public static Draft draft(Draft draft) {
        if (draft == null || draft.enrollStart() == null || draft.enrollEnd() == null || draft.startAt() == null
                || draft.endAt() == null || !draft.enrollStart().isBefore(draft.enrollEnd())
                || draft.enrollEnd().isAfter(draft.startAt()) || !draft.startAt().isBefore(draft.endAt())) {
            throw invalid("报名时间和活动排期不合法");
        }
        Rules rules = draft.rules();
        if (rules == null || !distinct(rules.plays()) || !distinct(rules.strategies())
                || rules.minPeople() < 1 || rules.minPeople() > rules.maxPeople() || rules.maxPeople() > 100
                || rules.minMinutes() < 1 || rules.minMinutes() > rules.maxMinutes() || rules.maxMinutes() > 43_200) {
            throw invalid("玩法、优惠或参数范围不合法");
        }
        if (rules.plays().contains(Play.OLD_BRINGS_NEW)
                && !new ActivityCustomerRule(rules.customerNewDays(), rules.customerMaxCompletedOrders()).isValid()) {
            throw invalid("注册天数须大于或等于 1，已完成订单数上限须大于或等于 0");
        }
        if (rules.plays().contains(Play.SKIP_GROUP) && rules.minPeople() != 1
                || rules.plays().stream().anyMatch(play -> play != Play.SKIP_GROUP) && rules.maxPeople() < 2) {
            throw invalid("配置的人数范围与已选玩法不符");
        }
        return new Draft(text(draft.name(), 100, true, "活动名称"), text(draft.description(), 1000, false, "活动说明"),
                draft.enrollStart(), draft.enrollEnd(), draft.startAt(), draft.endAt(),
                new Rules(List.copyOf(rules.plays()), List.copyOf(rules.strategies()), rules.minPeople(),
                        rules.maxPeople(), rules.minMinutes(), rules.maxMinutes(),
                        rules.customerNewDays(), rules.customerMaxCompletedOrders(), rules.requiredAudienceTagId(),
                        rules.requiredAudienceTagIds(), rules.audienceTagMatchMode(), rules.virtualGroupEnabled()));
    }

    public static Offer offer(Offer offer, Rules rules) {
        if (offer == null || offer.play() == null || !rules.plays().contains(offer.play())
                || offer.validMinutes() < rules.minMinutes() || offer.validMinutes() > rules.maxMinutes()
                || offer.tiers() == null) {
            throw invalid("报名玩法或有效期不在本场允许范围内");
        }
        List<Tier> tiers = offer.tiers();
        int minTiers = offer.play() == Play.TIERED ? 2 : 1;
        int maxTiers = offer.play() == Play.TIERED ? 10 : 1;
        if (tiers.size() < minTiers || tiers.size() > maxTiers) {
            throw invalid("报名档位数量不合法");
        }
        int previousPeople = 0;
        for (int index = 0; index < tiers.size(); index++) {
            Tier tier = tiers.get(index);
            if (tier == null || !rules.strategies().contains(tier.strategy()) || tier.people() <= previousPeople
                    || tier.people() < rules.minPeople() || tier.people() > rules.maxPeople()
                    || (offer.play() == Play.SKIP_GROUP ? tier.people() != 1 : tier.people() < 2)
                    || !validTier(tier)) {
                throw invalid("第 " + (index + 1) + " 档人数或优惠参数不合法");
            }
            Integer minimum = tier.minimumRealPaidCount();
            if (minimum != null && (!rules.virtualGroupEnabled() || minimum < 2 || minimum >= tier.people())) {
                throw invalid("第 " + (index + 1) + " 档的虚拟成团须由商城开放，且最低真实付款人数须至少为 2 且小于成团人数");
            }
            previousPeople = tier.people();
        }
        return new Offer(text(offer.goodsId(), 64, true, "商品编号"), offer.play(), offer.validMinutes(), List.copyOf(tiers));
    }

    public static String text(String value, int max, boolean required, String label) {
        String normalized = value == null ? "" : value.strip();
        if ((required && normalized.isBlank()) || normalized.length() > max) {
            throw invalid(label + "不合法");
        }
        return normalized;
    }

    private static boolean validTier(Tier tier) {
        Strategy strategy = tier.strategy();
        boolean discount = strategy == Strategy.ZK || strategy == Strategy.MZK;
        boolean thresholdRequired = strategy == Strategy.MJ || strategy == Strategy.MZK;
        return positive(tier.amount(), discount ? 4 : 2)
                && (!discount || tier.amount().compareTo(BigDecimal.ONE) < 0)
                && (thresholdRequired ? positive(tier.threshold(), 2) : tier.threshold() == null);
    }

    private static boolean positive(BigDecimal value, int scale) {
        return value != null && value.signum() > 0 && value.scale() <= scale
                && value.compareTo(new BigDecimal("10000000000")) < 0;
    }

    private static boolean distinct(List<?> values) {
        return values != null && !values.isEmpty() && values.stream().noneMatch(Objects::isNull)
                && new HashSet<>(values).size() == values.size();
    }

    private static MerchantException invalid(String message) {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, message);
    }
}
