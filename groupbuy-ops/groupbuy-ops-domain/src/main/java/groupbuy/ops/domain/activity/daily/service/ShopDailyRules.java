package groupbuy.ops.domain.activity.daily.service;

import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.model.valobj.ActivityCustomerRule;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** 校验活动结构、商家确认价格及店铺开场资格。 */
public final class ShopDailyRules {
    private static final Set<String> PLAY_TYPES = Set.of("ORDINARY", "LADDER", "OLD_BRINGS_NEW", "SKIP_GROUP");
    private static final BigDecimal MIN_PRICE = new BigDecimal("0.01");
    private static final BigDecimal MAX_PRICE = new BigDecimal("999999.99");

    private ShopDailyRules() {}

    /** 先验证活动结构，避免非法请求调用商城。 */
    public static void validateShape(ShopDailyActivity.Spec spec) {
        if (spec == null || spec.skuId() == null || !spec.skuId().matches("[A-Za-z0-9][A-Za-z0-9._-]{0,31}")
                || spec.name() == null || spec.name().isBlank() || spec.name().length() > 100
                || spec.playType() == null || !PLAY_TYPES.contains(spec.playType())
                || spec.startTime() == null || spec.endTime() == null || !spec.startTime().isBefore(spec.endTime())
                || spec.validMinutes() < 1 || spec.validMinutes() > 1440 || spec.userLimit() < 1 || spec.userLimit() > 100
                || spec.tiers() == null || spec.tiers().isEmpty() || spec.tiers().size() > 10) {
            throw invalid("请核对商品、玩法、活动名称和时间");
        }
        if ("OLD_BRINGS_NEW".equals(spec.playType())
                && !new ActivityCustomerRule(spec.customerNewDays(), spec.customerMaxCompletedOrders()).isValid()) {
            throw invalid("注册天数须大于或等于 1，已完成订单数上限须大于或等于 0");
        }
        boolean ladder = "LADDER".equals(spec.playType());
        boolean skip = "SKIP_GROUP".equals(spec.playType());
        if (ladder != (spec.tiers().size() > 1) || (!skip && spec.skipGroupPrice() != null)) {
            throw invalid("档位或免拼价与当前玩法不匹配");
        }
        if (skip && spec.skipGroupPrice() != null) {
            requireAmount(spec.skipGroupPrice());
        }
        ShopDailyActivity.Tier previous = null;
        for (var tier : spec.tiers()) {
            if (tier == null || (skip ? tier.targetCount() != 1 : tier.targetCount() < 2 || tier.targetCount() > 100)
                    || (skip && tier.leaderPrice() != null)) {
                throw invalid("请核对成团人数与团长价");
            }
            Integer minimum = tier.minimumRealPaidCount();
            if (minimum != null && (!"ORDINARY".equals(spec.playType()) || minimum < 2 || minimum >= tier.targetCount())) {
                throw invalid("普通日常拼团的最低真实付款人数须至少为 2 且小于成团人数");
            }
            requireAmount(tier.memberPrice());
            if (tier.leaderPrice() != null) {
                requireAmount(tier.leaderPrice());
                if (tier.leaderPrice().compareTo(tier.memberPrice()) > 0) {
                    throw invalid("团长价不得高于同档团员价");
                }
            }
            if (previous != null && (tier.targetCount() <= previous.targetCount()
                    || tier.memberPrice().compareTo(previous.memberPrice()) >= 0)) {
                throw invalid("阶梯成团人数应递增，团员价格应递减");
            }
            previous = tier;
        }
    }

    /** 核对玩法及各档实付价，使用保存时商城返回的原价作为校验基准。 */
    public static void validate(ShopDailyActivity.Spec spec, BigDecimal originalPrice, List<String> allowed,
                                BigDecimal minimumRatio, BigDecimal maximumDiscount) {
        validateShape(spec);
        requireAmount(originalPrice);
        if (allowed != null && !allowed.contains(spec.playType())) {
            throw invalid("商城未开放当前玩法");
        }
        for (var tier : spec.tiers()) {
            validatePrice(tier.memberPrice(), originalPrice, minimumRatio, maximumDiscount);
            if (tier.leaderPrice() != null) {
                validatePrice(tier.leaderPrice(), originalPrice, minimumRatio, maximumDiscount);
            }
        }
        if (spec.skipGroupPrice() != null) {
            validatePrice(spec.skipGroupPrice(), originalPrice, minimumRatio, maximumDiscount);
        }
    }

    /** 开场时仍暂停，或资格在原开场时间之后才变更为有效，都需要重新排期。 */
    public static boolean missedOpening(Instant start, String eligibility, Instant lastChange) {
        return !"ACTIVE".equals(eligibility) || !lastChange.isBefore(start);
    }

    /** 统一的活动配置校验错误。 */
    public static ShopSsoException invalid(String message) {
        return new ShopSsoException(400, "SHOP_DAILY_INVALID", message);
    }

    private static void requireAmount(BigDecimal amount) {
        if (amount == null || amount.stripTrailingZeros().scale() > 2
                || amount.compareTo(MIN_PRICE) < 0 || amount.compareTo(MAX_PRICE) > 0) {
            throw invalid("价格须为大于等于 0.01 元的有效金额，最多保留两位小数");
        }
    }

    private static void validatePrice(BigDecimal amount, BigDecimal original, BigDecimal floor, BigDecimal maximum) {
        if (amount.compareTo(original) > 0 || (floor != null && amount.compareTo(original.multiply(floor).setScale(2, RoundingMode.HALF_UP)) < 0)
                || (maximum != null && original.subtract(amount).compareTo(maximum) > 0)) {
            throw invalid("最终拼团价超出商品原价或商城允许的优惠范围");
        }
    }
}
