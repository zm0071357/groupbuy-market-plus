package groupbuy.ops.domain.activity.enforcement.adapter.repository;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuEnforcementPort;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** 平台监管的候选活动和持久化处置任务。 */
public interface ActivityEnforcementRepository extends CampaignSkuEnforcementPort {
    List<View> list(OpsPlatformEnum scope, String mallId, String merchantId, Type type, String keyword,
                    Instant now, int offset, int limit);

    /** 按平台范围校验商城的监管归属。 */
    boolean mallBelongsToPlatform(OpsPlatformEnum scope, String mallId);

    Optional<View> view(Key key);

    Optional<Takedown> find(Key key);

    /** 按归属锁定商城直接创建且仍可售的活动。 */
    boolean lockDirectActivity(Key key, Instant at);

    /** 按业务原有的锁顺序提交处置状态和任务。 */
    <T> T withDecision(Supplier<T> change);

    /** 与被处置对象进入关停中在同一事务提交。 */
    void register(Takedown takedown);

    List<Takedown> due(Instant now, int limit);

    boolean claim(Key key, Instant now, Instant leaseUntil);

    void retry(Key key, Instant leaseUntil, Instant retryAt);

    /** 写入确认时间及对应成功审计，重复确认无副作用。 */
    void complete(Key key, long operatorId, Instant at);
}
