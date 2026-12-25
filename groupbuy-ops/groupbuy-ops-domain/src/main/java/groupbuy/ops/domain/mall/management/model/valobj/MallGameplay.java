package groupbuy.ops.domain.mall.management.model.valobj;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

import java.util.Arrays;
import java.util.List;

/** 商城可用玩法，数据库掩码中的每一位对应一个稳定的玩法标识。 */
public record MallGameplay(int mask, int discountMask) {
    public static final MallGameplay ALL = new MallGameplay(15);

    public MallGameplay(int mask) {
        this(mask, 31);
    }

    /** 解析运营选择，空集合表示关闭全部玩法。 */
    public static MallGameplay parse(List<String> playTypes) {
        if (playTypes == null || playTypes.size() > Play.values().length) {
            throw invalid();
        }
        int mask = 0;
        for (String name : playTypes) {
            Play play = Arrays.stream(Play.values()).filter(value -> value.name().equals(name)).findFirst()
                    .orElseThrow(MallGameplay::invalid);
            if ((mask & play.bit) != 0) {
                throw invalid();
            }
            mask |= play.bit;
        }
        return new MallGameplay(mask);
    }

    /** 返回可用玩法，顺序与运营表单一致。 */
    public List<String> playTypes() {
        return Arrays.stream(Play.values()).filter(this::contains).map(Play::name).toList();
    }

    /** 判断是否可提交指定玩法，兼容大促接口中的阶梯拼团标识。 */
    public boolean allows(String playType) {
        String name = "TIERED".equals(playType) ? "LADDER" : playType;
        return Arrays.stream(Play.values()).anyMatch(play -> play.name().equals(name) && contains(play));
    }

    /** 商城关闭免拼时，仅收窄活动提交的有效玩法。 */
    public MallGameplay withoutSkipGroup() {
        return new MallGameplay(mask & ~Play.SKIP_GROUP.bit, discountMask);
    }

    /** 叠加商城常规玩法和优惠方式，免拼继续由独立开关控制。 */
    public MallGameplay withMallSelection(int playMask, int enabledDiscountMask) {
        return new MallGameplay(mask & (playMask | Play.SKIP_GROUP.bit), enabledDiscountMask);
    }

    /** 返回当前商城允许的优惠方式。 */
    public List<String> discountStrategies() {
        return new MallActivityPolicy(0, discountMask).enabledDiscountStrategies();
    }

    /** 判断活动是否可使用指定优惠方式。 */
    public boolean allowsDiscount(String strategy) {
        return new MallActivityPolicy(0, discountMask).allowsDiscount(strategy);
    }

    /** 返回审计中可阅读的玩法范围。 */
    public String description() {
        var labels = Arrays.stream(Play.values()).filter(this::contains).map(play -> play.label).toList();
        return labels.isEmpty() ? "全部关闭" : String.join("、", labels);
    }

    private boolean contains(Play play) {
        return (mask & play.bit) != 0;
    }

    private static OpsException invalid() {
        return new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, "请选择不重复的有效拼团玩法");
    }

    private enum Play {
        ORDINARY(1, "普通"), LADDER(2, "阶梯"), OLD_BRINGS_NEW(4, "老带新"), SKIP_GROUP(8, "免拼");

        private final int bit;
        private final String label;

        Play(int bit, String label) {
            this.bit = bit;
            this.label = label;
        }
    }
}
