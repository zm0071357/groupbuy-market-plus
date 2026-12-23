package groupbuy.market.plus.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 活动
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Activity {

    /**
     * 自增ID
     */
    private Long id;

    /**
     * 活动ID
     */
    private Long activityId;

    /** 活动所属商城，历史活动为空字符串。 */
    private String mallId;

    /** 活动所属商家，历史活动为空字符串。 */
    private String merchantId;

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
     * 拼团次数限制 - 一人可参与几次拼团
     */
    private Integer takeLimitCount;

    /**
     * 拼团目标 - 几人可以成团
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
     * 人群标签
     */
    private String tagId;

    /**
     * 人群标签规则范围（多选；1可见限制、2参与限制）
     */
    private String tagScope;

    /** 商城活动限定的参与人群标签 ID，空表示不限人群。 */
    private String requiredAudienceTagId;

    /** 已排序的商城标签 ID，以逗号分隔。空字符串表示不限，NULL 表示仍读取旧列。 */
    private String requiredAudienceTagIds;

    /** 参与资格要求命中任一标签或全部标签。 */
    private String audienceTagMatchMode;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

}
