package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 结算校验实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CheckSettleEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;


    /**
     * 用户ID
     */
    private String userId;

    /**
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String channel;

    /**
     * 外部交易单号
     */
    private String outTradeNo;

    /**
     * 外部交易单号支付完成时间
     */
    private Date outTradeNoPayTime;

}
