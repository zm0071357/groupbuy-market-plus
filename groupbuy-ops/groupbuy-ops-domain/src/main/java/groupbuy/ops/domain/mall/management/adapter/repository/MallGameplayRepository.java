package groupbuy.ops.domain.mall.management.adapter.repository;

import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;

import java.time.Instant;
import java.util.function.Function;

/** 持久化平台对商城的玩法限制，并协调活动提交和授权变更。 */
public interface MallGameplayRepository {
    /** 查询有效授权及最近一次对应变更，未配置时全开。 */
    View view(String mallId);

    /** 在商城授权锁内使用最新授权执行业务写操作。 */
    <T> T withCurrent(String mallId, Function<MallGameplay, T> operation);

    /** 同一事务内保存商城授权与变更前后的审计记录。 */
    View change(String mallId, MallGameplay gameplay, long actorId);

    /** 当前授权和同一时点的最后一次审计结果。 */
    record View(MallGameplay gameplay, Change latestChange) {}

    /** 仅返回该商城的玩法授权审计信息。 */
    record Change(long actorId, Instant changedAt, String description) {}
}
