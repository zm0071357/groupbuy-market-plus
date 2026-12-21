package groupbuy.market.plus.domain.trade.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * 锁单订单详情实体
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OrderDetailEntity {
    /** 已认证的商城及商家归属。空值供历史流程使用。 */
    private ActivityOwnerVO owner;

    /** 商城外部商品号及首次下单的参团意图，供锁单重试核对。 */
    private String externalGoodsId;
    private String requestedTeamId;
    private String requestedInviteId;
    private Long requestedTierId;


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
     * 商品ID
     */
    private String goodsId;

    /**
     * 商品名称
     */
    private String goodsName;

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

    /** 当前开团档位的最终团长价，空值表示沿用历史折扣。 */
    private BigDecimal leaderPrice;

    /** 活动配置的免拼实付价，空表示未启用。 */
    private BigDecimal skipGroupPrice;

    /** 试算返回的开团档位配置。 */
    @Builder.Default
    private List<GroupBuyTierVO> tiers = List.of();

}
