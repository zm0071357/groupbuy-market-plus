package groupbuy.market.plus.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 用户拼团订单
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GroupBuyTeamOrder {

    /**
     * 自增ID
     */
    private Long id;

    /** 接入商城标识，空字符串表示历史数据。 */
    private String mallId;
    /** 商城内的商家标识。 */
    private String merchantId;
    /** 锁单时的商城商品号，用于回放下单意图。 */
    private String externalGoodsId;
    /** 锁单请求传入的组队、邀请码和档位，空值表示未指定。 */
    private String requestedTeamId;
    private String requestedInviteId;
    private Long requestedTierId;
    /** 退单条件更新的目标订单状态。 */
    private Integer targetStatus;
    /** 订单是否由组队超时终结，用于重建完整的超时通知名单。 */
    private Boolean timeoutRefund;
    /** 最近一次金额不符的支付上报，金额单位为元。 */
    private BigDecimal reportedPaidAmount;
    private Date reportedPaidAt;

    /**
     * 用户ID
     */
    private String userId;

    /**
     * 组队ID
     */
    private String teamId;

    /**
     * 订单ID
     */
    private String orderId;

    /**
     * 邀请人ID
     */
    private String inviteUserId;

    /**
     * 活动ID
     */
    private Long activityId;

    /**
     * 活动开始时间
     */
    private Date startTime;

    /**
     * 活动结束时间
     */
    private Date endTime;

    /** 组队当前对外售卖截止时点，可能因活动下架提前。 */
    private Date teamSalesEndTime;

    /**
     * 商品ID
     */
    private String goodsId;

    /**
     * 渠道
     */
    private String source;

    /**
     * 来源
     */
    private String channel;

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
     * 是否为团长 0不是、1是
     */
    private Integer isHeader;

    /**
     * 状态；0初始锁定、1支付完成、2用户退单、3超时关单、4成团结算完成
     */
    private Integer status;

    /**
     * 外部交易单号-确保外部调用唯一幂等
     */
    private String outTradeNo;

    /**
     * 外部交易单号支付完成时间
     */
    private Date outTradeNoPayTime;

    /**
     * 退款外部交易单号
     */
    private String outRefundNo;

    /**
     * 退款完成时间
     */
    private Date outRefundNoCompleteTime;

    /**
     * 业务唯一ID
     */
    private String bizId;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

}

