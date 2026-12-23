package groupbuy.market.plus.domain.activity.model.valobj;

import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 运营档位活动的完整草稿，时间使用 UTC 时间点。 */
public record ActivityDraftVO(String name, String goodsId, String source, String channel,
                              Instant startTime, Instant endTime, Integer validMinutes, Integer userLimit,
                              List<GroupBuyTierVO> tiers, Boolean skipGroupEnabled, BigDecimal skipGroupPrice,
                              String eligibilityShopId, CustomerRuleVO customerRule,
                              String requiredAudienceTagId, List<String> requiredAudienceTagIds,
                              String audienceTagMatchMode) {

    private static final int DEFAULT_VALID_MINUTES = 30;
    private static final int DEFAULT_USER_LIMIT = 1;
    private static final String PLATFORM_ELIGIBILITY_MARKER = "__platform_old_brings_new__";

    /** 兼容已使用单标签的活动发布调用。 */
    public ActivityDraftVO(String name, String goodsId, String source, String channel, Instant startTime,
                           Instant endTime, Integer validMinutes, Integer userLimit, List<GroupBuyTierVO> tiers,
                           Boolean skipGroupEnabled, BigDecimal skipGroupPrice, String eligibilityShopId,
                           CustomerRuleVO customerRule, String requiredAudienceTagId) {
        this(name, goodsId, source, channel, startTime, endTime, validMinutes, userLimit, tiers,
                skipGroupEnabled, skipGroupPrice, eligibilityShopId, customerRule, requiredAudienceTagId, null, null);
    }

    /** 兼容不限定人群的活动配置。 */
    public ActivityDraftVO(String name, String goodsId, String source, String channel, Instant startTime,
                           Instant endTime, Integer validMinutes, Integer userLimit, List<GroupBuyTierVO> tiers,
                           Boolean skipGroupEnabled, BigDecimal skipGroupPrice, String eligibilityShopId,
                           CustomerRuleVO customerRule) {
        this(name, goodsId, source, channel, startTime, endTime, validMinutes, userLimit, tiers,
                skipGroupEnabled, skipGroupPrice, eligibilityShopId, customerRule, null);
    }

    /** 将旧单标签与新集合统一为可比较的发布规则。 */
    public ActivityDraftVO {
        var audience = ActivityAudienceRuleVO.resolve(requiredAudienceTagId, requiredAudienceTagIds, audienceTagMatchMode);
        requiredAudienceTagId = audience.singleTagId();
        requiredAudienceTagIds = audience.tagIds();
        audienceTagMatchMode = audience.matchMode();
    }

    /** 历史草稿和普通团传入空门槛。 */
    public ActivityDraftVO(String name, String goodsId, String source, String channel, Instant startTime,
                           Instant endTime, Integer validMinutes, Integer userLimit, List<GroupBuyTierVO> tiers,
                           Boolean skipGroupEnabled, BigDecimal skipGroupPrice, String eligibilityShopId) {
        this(name, goodsId, source, channel, startTime, endTime, validMinutes, userLimit, tiers,
                skipGroupEnabled, skipGroupPrice, eligibilityShopId, null);
    }

    /** 校验新活动门槛。老带新省略两个字段时采用默认值。 */
    public static CustomerRuleVO resolveCustomerRule(boolean oldBringsNew, Integer days, Integer orders) {
        if (days == null && orders == null) {
            return oldBringsNew ? CustomerRuleVO.DEFAULT : null;
        }
        if (!oldBringsNew || days == null || orders == null || days < 1 || orders < 0) {
            throw new AppException(ResponseCodeEnum.E0036.getCode(), "老带新门槛无效");
        }
        return new CustomerRuleVO(days, orders);
    }

    /** 构建商城普通团草稿，未指定有效期和每人参与上限时使用默认配置。 */
    public static ActivityDraftVO merchantGroup(String name, String goodsId, Instant startTime, Instant endTime,
                                                Integer validMinutes, Integer userLimit, Integer targetCount,
                                                BigDecimal memberPrice) {
        return new ActivityDraftVO(name, goodsId, ActivityOwnerVO.OPEN_SOURCE, ActivityOwnerVO.OPEN_CHANNEL,
                startTime, endTime, validMinutes == null ? DEFAULT_VALID_MINUTES : validMinutes,
                userLimit == null ? DEFAULT_USER_LIMIT : userLimit,
                List.of(new GroupBuyTierVO(1L, targetCount, memberPrice)), false, null, null);
    }

    /** 显式开关优先，启用时沿用旧店铺标识或记录平台级资格标记。 */
    public static String resolveOldBringsNewEligibility(Boolean enabled, String legacyShopId) {
        if (Boolean.FALSE.equals(enabled)) {
            return null;
        }
        if (Boolean.TRUE.equals(enabled) && legacyShopId == null) {
            return PLATFORM_ELIGIBILITY_MARKER;
        }
        return legacyShopId;
    }

    /** 草稿已启用店铺级或平台级老带新活动。 */
    public boolean oldBringsNewEnabled() {
        return eligibilityShopId != null;
    }

    /** 返回历史配置保存的店铺标识，平台级活动没有店铺标识。 */
    public String legacyEligibilityShopId() {
        return PLATFORM_ELIGIBILITY_MARKER.equals(eligibilityShopId) ? null : eligibilityShopId;
    }
}
