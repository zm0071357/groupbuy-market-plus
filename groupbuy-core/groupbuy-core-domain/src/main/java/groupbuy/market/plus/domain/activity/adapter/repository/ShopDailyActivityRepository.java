package groupbuy.market.plus.domain.activity.adapter.repository;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;

import java.math.BigDecimal;
import java.time.Instant;

/** 店铺固定价拼团按归属和发布键查询，原子变更销售状态。 */
public interface ShopDailyActivityRepository {
    /** 生效同一次已保存的报价，重试返回原核心活动编号。 */
    long publish(String dailyId, ActivityOwnerVO owner, String goodsName, BigDecimal originalPrice, ActivityDraftVO draft);

    /** 查询已生效过的核心活动编号，未知活动返回空值。 */
    Long findActivityId(String dailyId, ActivityOwnerVO owner);

    /** 判断同一店铺和 SKU 是否已有相交的可售排期。 */
    boolean hasSaleConflict(ActivityOwnerVO owner, String skuId, Instant startTime, Instant endTime);

    /** 停止新开团和参团，保留已生效结果及已有订单状态。 */
    boolean stopSales(String dailyId, ActivityOwnerVO owner);

    /** 平台违规下架时，同时禁止该活动在途团虚拟成团。 */
    boolean stopSales(String dailyId, ActivityOwnerVO owner, boolean platformTakedown);
}
