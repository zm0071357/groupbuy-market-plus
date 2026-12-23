package groupbuy.market.plus.domain.activity.model.valobj;

import com.alibaba.fastjson.annotation.JSONField;
import groupbuy.market.plus.types.common.Constants;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import lombok.*;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivityVO {

    /**
     * 活动ID
     */
    private Long activityId;

    /** 老带新资格所属店铺，空表示不限新老客。 */
    private String eligibilityShopId;

    /** 活动明确配置的老带新门槛，历史活动为空。 */
    private CustomerRuleVO customerRule;

    /** 活动配置的免拼实付价，空表示未启用。 */
    private BigDecimal skipGroupPrice;

    /** 大促生效时确认的单件商品原价，组队报价以此为基准。 */
    private BigDecimal campaignOriginalPrice;

    /** 当前大促商品是否仅开放免拼。 */
    public boolean isCampaignSkipOnly() {
        return campaignOriginalPrice != null && skipGroupPrice != null && (tiers == null || tiers.isEmpty());
    }

    /** 运营活动的开团开关，历史活动为空。 */
    private Boolean openingEnabled;

    /**
     * 活动名称
     */
    private String activityName;

    /**
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String channel;

    /**
     * 商品ID
     */
    private String goodsId;

    /**
     * 折扣组合配置
     */
    private List<GroupBuyDiscount> groupBuyDiscountList;

    /** 可选拼团档位，空集合表示普通拼团。 */
    @Builder.Default
    private List<GroupBuyTierVO> tiers = List.of();

    /**
     * 拼团方式（0自动成团、1达成目标拼团）
     */
    private Integer groupType;

    /**
     * 拼团次数限制
     */
    private Integer takeLimitCount;

    /**
     * 拼团目标
     */
    private Integer target;

    /**
     * 拼团时长（分钟）
     */
    private Integer validTime;

    /**
     * 活动状态（0创建、1生效、2过期、3废弃）
     */
    private Integer status;

    /**
     * 活动开始时间
     */
    private Date startTime;

    /**
     * 活动结束时间
     */
    private Date endTime;

    /**
     * 人群标签规则标识
     */
    private String tagId;

    /**
     * 人群标签规则范围
     */
    private String tagScope;

    /** 商城活动限定的参与人群标签 ID，空表示不限人群。 */
    private String requiredAudienceTagId;

    /** 商城活动选择的人群标签。未写入新字段的历史快照使用单标签。 */
    private List<String> requiredAudienceTagIds;

    /** 多标签匹配方式。历史记录缺省为 ANY。 */
    private String audienceTagMatchMode;

    /** 返回活动所选标签，空集合表示不限人群。资格规则字段不写入试算日志。 */
    @JSONField(serialize = false)
    public List<String> getRequiredAudienceTagIds() {
        return requiredAudienceTagIds == null
                ? requiredAudienceTagId == null ? List.of() : List.of(requiredAudienceTagId)
                : List.copyOf(requiredAudienceTagIds);
    }

    /** 返回当前活动的人群匹配模式。 */
    @JSONField(serialize = false)
    public String getAudienceTagMatchMode() {
        return audienceTagMatchMode == null ? ActivityAudienceRuleVO.ANY : audienceTagMatchMode;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class GroupBuyDiscount {

        /**
         * 折扣标题
         */
        private String discountName;

        /**
         * 折扣描述
         */
        private String discountDesc;

        /**
         * 折扣类型（0:base、1:tag）
         */
        private DiscountTypeEnum discountType;

        /**
         * 营销优惠计划（ZJ:直减、MJ:满减、N元购）
         */
        private String marketPlan;

        /**
         * 营销优惠表达式
         */
        private String marketExpr;

        /**
         * 人群标签，特定优惠限定
         */
        private String tagId;
    }

    /**
     * 人群标签用户 - 可见限制
     * 该值为1 - 不可见
     * 该值为2 - 可见
     * 没设置 - 可见
     *
     */
    public boolean isVisible() {
        String[] split = StringUtils.defaultString(tagScope).split(Constants.SPLIT);
        return split.length == 0 || !"1".equals(split[0]);
    }

    /**
     * 人群标签用户 - 可参与限制
     * 该值为1 - 不可参与
     * 该值为2 - 可参与
     * 没设置 - 可参与
     */
    public boolean isEnable() {
        String[] split = StringUtils.defaultString(tagScope).split(Constants.SPLIT);
        return split.length != 2 || !"1".equals(split[1]);
    }

}
