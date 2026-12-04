package groupbuy.market.plus.domain.trade.adapter.event;

import lombok.Data;

/**
 * 订单退单消息
 */
@Data
public class OrderRefundMessage {
    /** 接入商城与商家归属，历史消息可省略。 */
    private String mallId;
    private String merchantId;


    /**
     * 退单类型
     */
    private Integer type;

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

}
