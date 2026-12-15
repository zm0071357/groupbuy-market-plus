package groupbuy.market.plus.infrastructure.dao.po;

import lombok.Data;

/** 在发布事务中记录运营商品报名与核心活动的一对一关系。 */
@Data
public class CampaignProduct {
    /** 核心活动主键，尚未发布时为空。 */
    private Long activityId;

    /** 首次发布生效的报名意图，供请求超时后的幂等校验。 */
    private String campaignRequest;
    /** 发布结果的商城归属，尚未发布时为空。 */
    private String mallId;
    /** 发布结果的店铺归属，尚未发布时为空。 */
    private String merchantId;
    /** 关闭后拒绝同一报名再次发布。 */
    private boolean offline;
}
