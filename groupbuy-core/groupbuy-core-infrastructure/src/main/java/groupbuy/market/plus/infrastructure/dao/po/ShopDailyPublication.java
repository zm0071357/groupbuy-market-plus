package groupbuy.market.plus.infrastructure.dao.po;

import lombok.Data;

/** 店铺日常活动在核心服务的生效与关闭记录。 */
@Data
public class ShopDailyPublication {
    /** 核心活动编号，未生效为空。 */
    private Long activityId;
    /** 已保存活动报价的稳定表示，用于重试时核对相同意图。 */
    private String request;
    /** 停止后禁止用同一日常活动编号再次开场。 */
    private boolean stopped;
}
