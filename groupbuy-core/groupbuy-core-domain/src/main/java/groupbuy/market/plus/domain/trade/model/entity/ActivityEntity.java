package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityAudienceRuleVO;
import groupbuy.market.plus.domain.trade.model.valobj.ActivityStatusEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.List;

/**
 * 活动实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivityEntity {

    /**
     * 活动ID
     */
    private Long activityId;

    /** 活动发布时选定的商城人群标签，空表示不限。 */
    private String requiredAudienceTagId;

    /** 商城活动选择的人群标签。未写入新字段的历史快照使用单标签。 */
    private List<String> requiredAudienceTagIds;

    /** 多标签匹配方式。历史记录缺省为 ANY。 */
    private String audienceTagMatchMode;

    /** 返回活动所选标签，空集合表示不限人群。 */
    public List<String> getRequiredAudienceTagIds() {
        return requiredAudienceTagIds == null
                ? requiredAudienceTagId == null ? List.of() : List.of(requiredAudienceTagId)
                : List.copyOf(requiredAudienceTagIds);
    }

    /** 返回当前活动的人群匹配模式。 */
    public String getAudienceTagMatchMode() {
        return audienceTagMatchMode == null ? ActivityAudienceRuleVO.ANY : audienceTagMatchMode;
    }

    /** 运营活动的开团开关，历史活动为空。 */
    private Boolean openingEnabled;

    /**
     * 活动名称
     */
    private String activityName;

    /**
     * 折扣组合
     */
    private String discountExpr;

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
     * 活动状态枚举
     */
    private ActivityStatusEnum activityStatusEnum;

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

}
