package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.RefundTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 退单校验实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PreRefundEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;

    /** 超时扫描或归属检查后确定的内部订单号。 */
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
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String channel;

    /**
     * 是否超时退单 - 超时组队的订单将全部退单，团长退单时无需选出新团长
     */
    private boolean timeoutRefund;

}
