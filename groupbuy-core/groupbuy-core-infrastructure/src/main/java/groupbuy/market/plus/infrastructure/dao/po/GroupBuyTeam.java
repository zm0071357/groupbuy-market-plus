package groupbuy.market.plus.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 拼团
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GroupBuyTeam {
    /** 开团时生效的最低真实付款人数，空值表示关闭虚拟成团。 */
    private Integer minimumRealPaidCount;

    /** 记录成团时的方式，退款后继续保留。 */
    private Boolean virtualCompleted;

    /** 成团时补足的名额数，常规成团为零。 */
    private Integer virtualCompletedCount;

    /** 因平台违规下架只能按真实付款人数成团。 */
    private Boolean virtualCompletionBlocked;


    /**
     * 自增ID
     */
    private Long id;

    /** 接入商城标识，空字符串表示历史数据。 */
    private String mallId;
    /** 商城内的商家标识。 */
    private String merchantId;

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

    /** 开团时的新客注册天数门槛，普通团和升级前的记录为空。 */
    private Integer customerNewDays;
    /** 开团时的新客已完成订单数上限，普通团和升级前的记录为空。 */
    private Integer customerMaxCompletedOrders;

    /**
     * 商品ID
     */
    private String goodsId;

    /** 开团时是否为多档阶梯团。无法确认的存量组队不得免拼。 */
    private Boolean tiered;

    /** 开团选择的档位，商城单档普通团也会有档位编号。 */
    private Long tierId;

    /** 是否为免拼交易，缺省走现有拼团规则。 */
    private Boolean skipGroup;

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
     * 状态（0-拼单中、1-完成、2-失败、3-完成 - 存在退单）
     */
    private Integer status;

    /**
     * 开始时间
     */
    private Date startTime;

    /**
     * 结束时间
     */
    private Date endTime;

    /** 已确定的支付补报截止时点。 */
    private Date paymentReportDeadline;

    /**
     * 回调类型
     */
    private String notifyType;

    /**
     * 成团回调地址 - HTTP
     */
    private String notifyUrl;

    /** MQ 回调路由键。商城组队在开团时保存其交易结果通知路由。 */
    private String notifyMQ;

    /** 商城交易结果通知的 MQ 交换机。历史组队和 HTTP 组队为空。 */
    private String notifyExchange;

    /**
     * 退单回调主题 - MQ
     */
    private String refundNotifyMQ;

    /**
     * 团长退单补偿回调地址 - HTTP
     */
    private String headerRefundNotifyUrl;

    /**
     * 团长退单补偿回调主题 - MQ
     */
    private String headerRefundNotifyMQ;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

}

