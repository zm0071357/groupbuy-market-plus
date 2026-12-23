package groupbuy.ops.domain.mall.management.adapter.repository;

import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;

import java.util.function.Function;
import java.util.function.Supplier;

/** 查询商城玩法并协调经营设置与活动提交。 */
public interface MallGameplayRepository {
    /** 查询当前商城可用的玩法和优惠方式。 */
    MallGameplay effective(String mallId);

    /** 在商城配置锁内按最新规则执行业务写操作。 */
    <T> T withCurrent(String mallId, Function<MallGameplay, T> operation);

    /** 在同一商城配置锁内更新经营设置。 */
    <T> T withMallPolicyLock(String mallId, Supplier<T> operation);
}
