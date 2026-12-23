package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 锁单校验实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CheckLockEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;


    /**
     * 活动ID
     */
    private Long activityId;

    /** 老带新资格所属店铺，空表示不限新老客。 */
    private String eligibilityShopId;

    /** 开团时试算读取的活动门槛，历史活动为空。 */
    private CustomerRuleVO activityCustomerRule;

    /** 本次商城订单号，查询历史次数时排除。 */
    private String outTradeNo;

    /** 本次锁单商品 ID */
    private String goodsId;

    /** 档位适用的来源与渠道。 */
    private String source;
    private String channel;

    /**
     * 用户ID
     */
    private String userId;

    /**
     * 组队ID
     */
    private String teamId;

    /** 请求选择的拼团档位，参团时可省略。 */
    private Long tierId;

    /**
     * 邀请码
     */
    private String inviteId;

}
