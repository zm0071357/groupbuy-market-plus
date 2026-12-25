package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 退单实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RefundOrderEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;

    /** 策略判定时的订单状态，兼容已成团的历史付款订单。 */
    private OrderStatusEnum expectedStatus;


    /**
     * 用户ID
     */
    private String userId;

    /**
     * 拼团组队ID
     */
    private String teamId;

    /**
     * 活动ID
     */
    private Long activityId;

    /**
     * 订单ID
     */
    private String orderId;

    /**
     * 外部交易单号
     */
    private String outTradeNo;

    /**
     * 是否由超时任务触发。
     */
    private boolean timeoutRefund;

}
