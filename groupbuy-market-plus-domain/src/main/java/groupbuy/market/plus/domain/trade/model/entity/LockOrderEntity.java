package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 锁单订单实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LockOrderEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;

    /** 复用商城订单号时用于核对原下单意图及支付时限。 */
    private Long activityId;
    private String goodsId;
    private String externalGoodsId;
    private String userId;
    private String requestedTeamId;
    private String requestedInviteId;
    private Long requestedTierId;
    private Date createTime;
    private Date startTime;
    private Date endTime;

    /** 商城最近一次金额不符的付款报告，用于对账。 */
    private BigDecimal reportedPaidAmount;
    private Date reportedPaidAt;


    /**
     * 组队ID
     */
    private String teamId;

    /**
     * 订单ID
     */
    private String orderId;

    /**
     * 是否为团长
     */
    private Boolean isHeader;

    /**
     * 原始价格
     */
    private BigDecimal originalPrice;

    /**
     * 折扣价格
     */
    private BigDecimal deductionPrice;
    /**
     * 支付价格
     */
    private BigDecimal payPrice;

    /**
     * 外部交易单号-确保外部调用唯一幂等
     */
    private String outTradeNo;

    /**
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String channel;

    /**
     * 外部交易单号支付完成时间
     */
    private Date outTradeNoPayTime;

    /**
     * 订单状态枚举
     */
    private OrderStatusEnum orderStatusEnum;

}
