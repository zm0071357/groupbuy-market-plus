package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 拼团组队实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GroupBuyTeamEntity {
    /** 开团时生效的最低真实付款人数，空值表示关闭虚拟成团。 */
    private Integer minimumRealPaidCount;

    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;


    /**
     * 组队ID
     */
    private String teamId;

    /**
     * 活动ID
     */
    private Long activityId;

    /** 老带新资格所属店铺，空表示不限新老客。 */
    private String eligibilityShopId;

    /** 已开团的老带新门槛，普通团不保存。 */
    private CustomerRuleVO customerRule;

    /** 运营活动的开团开关，历史活动为空。 */
    private Boolean openingEnabled;

    /**
     * 商品ID
     */
    private String goodsId;

    /** 档位适用的来源与渠道。 */
    private String source;
    private String channel;

    /** 开团时选定的档位，普通团为空。 */
    private Long tierId;

    /** 是否为免拼交易，缺省走现有拼团规则。 */
    private Boolean skipGroup;

    /** 档位组队保存的商品原价和团员价，单位为元。 */
    private BigDecimal originalPrice;
    private BigDecimal memberPrice;

    /**
     * 拼团开始时间
     */
    private Date startTime;

    /**
     * 拼团结束时间
     */
    private Date endTime;

    /**
     * 拼团时长
     */
    private Integer validTime;

    /**
     * 目标数量
     */
    private Integer targetCount;

    /**
     * 完成数量
     */
    private Integer completeCount;

    /**
     * 锁单数量
     */
    private Integer lockCount;

    /**
     * 拼团状态枚举
     */
    private TeamStatusEnum teamStatusEnum;

    /**
     * 回调设置
     */
    private NotifyConfigVO notifyConfigVO;
}
