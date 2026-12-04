package groupbuy.market.plus.domain.trade.model.entity;

import java.math.BigDecimal;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 完成支付订单实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OrderPaySuccessEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;

    /** 商城确认的实付金额，单位为元。 */
    private BigDecimal paidAmount;
    private String orderId;


    /**
     * 用户ID
     */
    private String userId;

    /**
     * 外部交易单号
     */
    private String outTradeNo;

    /**
     * 外部交易单号支付完成时间
     */
    private Date outTradeNoPayTime;

    /**
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String channel;

    /** 返回与历史 DATETIME 列相同的精度，用于持久化和幂等比较。 */
    public Date paymentTimeAtSecondPrecision() {
        return new Date(Math.floorDiv(outTradeNoPayTime.getTime(), 1000) * 1000);
    }
}
