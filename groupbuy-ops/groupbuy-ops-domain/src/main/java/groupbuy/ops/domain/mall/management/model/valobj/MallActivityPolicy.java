package groupbuy.ops.domain.mall.management.model.valobj;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

import java.util.Arrays;
import java.util.List;

/** 商城对日常拼团和大促的玩法与优惠策略选择，免拼单独配置。 */
public record MallActivityPolicy(int playMask, int discountMask) {
    private static final int ALL_PLAY_MASK = 7;
    private static final int ALL_DISCOUNT_MASK = 31;
    public static final MallActivityPolicy DEFAULT = new MallActivityPolicy(ALL_PLAY_MASK, ALL_DISCOUNT_MASK);

    /** 仅接受已定义的玩法和优惠策略位。 */
    public MallActivityPolicy {
        if ((playMask & ~ALL_PLAY_MASK) != 0 || (discountMask & ~ALL_DISCOUNT_MASK) != 0) {
            throw invalid();
        }
    }

    /** 解析商城选择并拒绝未知标识和重复选项。 */
    public static MallActivityPolicy parse(List<String> playTypes, List<String> discountStrategies) {
        int playMask = MallGameplay.parse(playTypes).mask();
        if (discountStrategies == null || discountStrategies.size() > Discount.values().length) {
            throw invalid();
        }
        int discountMask = 0;
        for (String name : discountStrategies) {
            Discount discount = Arrays.stream(Discount.values()).filter(value -> value.name().equals(name))
                    .findFirst().orElseThrow(MallActivityPolicy::invalid);
            if ((discountMask & discount.bit) != 0) {
                throw invalid();
            }
            discountMask |= discount.bit;
        }
        return new MallActivityPolicy(playMask, discountMask);
    }

    /** 返回商城保存的非免拼玩法选择。 */
    public List<String> enabledPlayTypes() {
        return new MallGameplay(playMask).playTypes();
    }

    /** 返回商城保存的优惠策略选择。 */
    public List<String> enabledDiscountStrategies() {
        return Arrays.stream(Discount.values()).filter(this::contains).map(Discount::name).toList();
    }

    /** 判断商城是否允许提交指定优惠策略。 */
    public boolean allowsDiscount(String strategy) {
        return Arrays.stream(Discount.values()).anyMatch(discount -> discount.name().equals(strategy) && contains(discount));
    }

    private boolean contains(Discount discount) {
        return (discountMask & discount.bit) != 0;
    }

    private static OpsException invalid() {
        return new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请选择不重复的有效拼团玩法和优惠策略");
    }

    private enum Discount {
        ZJ(1), MJ(2), ZK(4), MZK(8), N(16);

        private final int bit;

        Discount(int bit) {
            this.bit = bit;
        }
    }
}
