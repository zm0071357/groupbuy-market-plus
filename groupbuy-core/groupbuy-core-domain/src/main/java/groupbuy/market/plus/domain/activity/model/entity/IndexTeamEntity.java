package groupbuy.market.plus.domain.activity.model.entity;


import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 商品详情页面 - 拼团组队信息实体
 */
@Data
@Builder(toBuilder = true)
@AllArgsConstructor
@NoArgsConstructor
public class IndexTeamEntity {

    /**
     * 组队ID
     */
    private String teamId;

    /** 开团时的档位和团员价，普通团为空。 */
    private Long tierId;

    private BigDecimal memberPrice;

    /** 已开团的老带新门槛，空表示普通团。 */
    private CustomerRuleVO customerRule;

    /** 当前用户已参加过该组队。 */
    private boolean alreadyJoined;

    /** 当前用户按该团门槛的参团资格，普通团为空。 */
    private Boolean canJoin;
    private ResponseCodeEnum joinRejection;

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
     * 拼团开始时间
     */
    private Date startTime;

    /**
     * 拼团结束时间
     */
    private Date endTime;

}
