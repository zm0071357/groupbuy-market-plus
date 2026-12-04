package groupbuy.market.plus.domain.activity.model.entity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 营销商品
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MarketProductEntity {

    /**
     * 用户ID
     */
    private String userId;

    /**
     * 商品ID
     */
    private String goodsId;

    /**
     * 活动ID
     */
    private Long activityId;

    /**
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String channel;

    /** 经商城认证取得的归属，携带归属时 goodsId 使用商城商品号。 */
    private ActivityOwnerVO owner;

}
