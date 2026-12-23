package groupbuy.market.plus.domain.activity.model.valobj;

import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * 商品活动配置值对象
 */
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SCSkuActivityVO {

    /**
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String chanel;

    /**
     * 活动ID
     */
    private Long activityId;

    /** 老带新资格所属店铺，空表示不限新老客。 */
    private String eligibilityShopId;

    /** 活动明确配置的老带新门槛，历史活动为空。 */
    private CustomerRuleVO customerRule;

    /** 活动配置的免拼实付价，空表示未启用。 */
    private BigDecimal skipGroupPrice;

    /** 活动发布时保存的单件商品原价。 */
    private BigDecimal campaignOriginalPrice;

    /**
     * 商品ID
     */
    private String goodsId;

    /** 可选拼团档位，空集合表示普通拼团。 */
    @Builder.Default
    private List<GroupBuyTierVO> tiers = List.of();

}
