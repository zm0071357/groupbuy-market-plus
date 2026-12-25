package groupbuy.ops.domain.activity.campaign.service;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.types.exception.MerchantException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.*;

/** 按本场大促规则与商城商品信息约束报名价格。 */
public final class ShopCampaignEnrollmentRules {
    private static final BigDecimal MAX_PRICE = new BigDecimal("999999.99");

    private ShopCampaignEnrollmentRules() {}

    /** 保存最终价与试算信息，商品原价只取提交时商城复核的结果。 */
    public static PriceSnapshot snapshot(Campaign campaign, EnrollmentInput input, String goodsName,
                                         BigDecimal originalPrice, List<String> allowedPlays,
                                         BigDecimal minimumDiscountRatio, BigDecimal maximumDiscountAmount, Instant now) {
        if (input == null || !validSku(input.skuId()) || input.tiers() == null
                || input.tiers().isEmpty() || input.tiers().size() > 10) {
            throw invalid("商品或报价档位不合法");
        }
        Play play = parsePlay(input.playType());
        String storedPlay = play == Play.TIERED ? "LADDER" : play.name();
        if (allowedPlays != null && !allowedPlays.contains(storedPlay)) {
            throw invalid("商城未开放此拼团玩法");
        }
        BigDecimal original = money(originalPrice);
        List<Tier> rules = new ArrayList<>(input.tiers().size());
        List<PriceTier> prices = new ArrayList<>(input.tiers().size());
        BigDecimal previous = null;
        for (PriceTier tier : input.tiers()) {
            if (tier == null) {
                throw invalid("报价档位不合法");
            }
            BigDecimal member = price(tier.memberPrice(), original, minimumDiscountRatio, maximumDiscountAmount);
            BigDecimal leader = tier.leaderPrice() == null ? null
                    : price(tier.leaderPrice(), original, minimumDiscountRatio, maximumDiscountAmount);
            if ((leader != null && leader.compareTo(member) > 0)
                    || (previous != null && member.compareTo(previous) >= 0)) {
                throw invalid("团长价不得高于团员价，阶梯价应逐档递减");
            }
            previous = member;
            Strategy selected = strategy(tier.strategy());
            BigDecimal amount = tier.amount() == null && selected == Strategy.N ? member : tier.amount();
            rules.add(new Tier(tier.targetCount(), selected, amount, tier.threshold(), tier.minimumRealPaidCount()));
            prices.add(new PriceTier(tier.targetCount(), member, leader, selected.name(), amount, tier.threshold(),
                    tier.minimumRealPaidCount()));
        }
        try {
            CampaignRules.offer(new Offer(input.skuId(), play, input.validMinutes(), rules), campaign.draft().rules());
        } catch (MerchantException failure) {
            throw invalid(failure.getMessage());
        }
        BigDecimal skipPrice = input.skipGroupPrice() == null ? null
                : price(input.skipGroupPrice(), original, minimumDiscountRatio, maximumDiscountAmount);
        if (play == Play.SKIP_GROUP) {
            if (prices.get(0).leaderPrice() != null || (skipPrice != null && skipPrice.compareTo(prices.get(0).memberPrice()) != 0)) {
                throw invalid("免拼仅支持一个最终价格");
            }
            skipPrice = prices.get(0).memberPrice();
        } else if (skipPrice != null) {
            throw invalid("非免拼玩法不可指定免拼价");
        }
        if (goodsName == null || goodsName.isBlank() || goodsName.length() > 128) {
            throw invalid("商城返回的商品名称不合法");
        }
        return new PriceSnapshot(new EnrollmentInput(input.skuId(), storedPlay, input.validMinutes(),
                List.copyOf(prices), skipPrice), original, goodsName, now);
    }

    /** 校验报名只能在商城已经公开的报名时段提交。 */
    public static void requireEnrollment(Campaign campaign, Instant now) {
        if (campaign.status() != CampaignStatus.PUBLISHED || now.isBefore(campaign.draft().enrollStart())
                || !now.isBefore(campaign.draft().enrollEnd())) {
            throw conflict("当前不在大促报名期");
        }
    }

    /** 资格在原定开场后才恢复时不能补开本场。 */
    public static boolean disqualifiedAtOpening(Instant opening, String eligibility, Instant changedAt) {
        return !"ACTIVE".equals(eligibility) || changedAt == null || !changedAt.isBefore(opening);
    }

    public static boolean validSku(String value) {
        return value != null && value.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,31}");
    }

    public static ShopSsoException invalid(String reason) {
        return new ShopSsoException(400, "SHOP_CAMPAIGN_INVALID", reason);
    }

    public static ShopSsoException conflict(String reason) {
        return new ShopSsoException(409, "SHOP_CAMPAIGN_CONFLICT", reason);
    }

    private static Play parsePlay(String value) {
        if ("LADDER".equals(value)) {
            return Play.TIERED;
        }
        try {
            return Play.valueOf(value == null ? "" : value);
        } catch (IllegalArgumentException failure) {
            throw invalid("报名玩法不合法");
        }
    }

    private static Strategy strategy(String value) {
        if (value == null || value.isBlank()) {
            return Strategy.N;
        }
        try {
            return Strategy.valueOf(value);
        } catch (IllegalArgumentException failure) {
            throw invalid("报名优惠策略不合法");
        }
    }

    private static BigDecimal money(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 2
                || value.compareTo(MAX_PRICE) > 0) {
            throw invalid("价格必须大于 0，最多两位小数");
        }
        return value.setScale(2);
    }

    private static BigDecimal price(BigDecimal value, BigDecimal original, BigDecimal floor, BigDecimal cap) {
        BigDecimal adjusted = money(value);
        if (adjusted.compareTo(original) > 0
                || (floor != null && adjusted.compareTo(original.multiply(floor).setScale(2, RoundingMode.HALF_UP)) < 0)
                || (cap != null && original.subtract(adjusted).compareTo(cap) > 0)) {
            throw invalid("当前报价超出商城允许的优惠范围");
        }
        return adjusted;
    }
}
