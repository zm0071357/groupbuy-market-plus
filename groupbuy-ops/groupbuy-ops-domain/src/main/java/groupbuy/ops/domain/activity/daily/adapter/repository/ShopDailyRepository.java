package groupbuy.ops.domain.activity.daily.adapter.repository;

import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** 按单店管理日常活动配置和后台发布任务。 */
public interface ShopDailyRepository {
    /** 用店铺关联行锁串行处理排期与配置变动。 */
    <T> T withShopLock(String mallId, String merchantId, Supplier<T> work);

    /** 按所属商城和店铺查询活动。 */
    Optional<ShopDailyActivity> find(String mallId, String merchantId, String id);

    /** 锁定处置范围内的活动，读取调度最新提交的状态。 */
    Optional<ShopDailyActivity> findForUpdate(String mallId, String merchantId, String id);

    /** 分页读取本店的日常活动。 */
    List<ShopDailyActivity> list(String mallId, String merchantId, int offset, int limit);

    /** 查找所选商品在本店的其他有效排期。 */
    boolean overlaps(ShopDailyActivity candidate);

    /** 新建活动草稿。 */
    void insert(ShopDailyActivity activity);

    /** 按原版本更新活动或领取一次后台执行权。 */
    boolean replace(ShopDailyActivity previous, ShopDailyActivity revised);

    /** 查找已到开场、关场或重试时间的活动。 */
    List<ShopDailyActivity> due(Instant now, int limit);
}
