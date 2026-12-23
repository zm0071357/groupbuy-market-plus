package groupbuy.ops.domain.activity.daily.adapter.port;

import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import java.util.Optional;

/** 将店铺最终保存的活动以幂等方式同步到拼团核心。 */
public interface ShopDailyCorePort {
    /** 查询同店 SKU 已存在于核心的时段冲突。 */
    boolean overlaps(String mallId, String merchantId, ShopDailyActivity.Spec spec);

    /** 对账是否已有核心活动。 */
    Optional<String> find(ShopDailyActivity activity);

    /** 发布固定价格的核心活动，返回核心活动编号。 */
    String open(ShopDailyActivity activity);

    /** 停止新增开团和参团，已锁单订单按核心规则继续处理。 */
    void end(ShopDailyActivity activity);

    /** 关停时可明确标记为平台违规下架。 */
    void end(ShopDailyActivity activity, boolean platformTakedown);

    /** 关闭指定商城店铺直接创建的普通活动。 */
    void endDirect(String mallId, String merchantId, long activityId, boolean platformTakedown);
}
