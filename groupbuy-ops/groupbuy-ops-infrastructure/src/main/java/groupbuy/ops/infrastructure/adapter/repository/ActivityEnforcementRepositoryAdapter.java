package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.activity.enforcement.adapter.repository.ActivityEnforcementRepository;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.*;
import groupbuy.ops.infrastructure.dao.ActivityEnforcementDao;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import groupbuy.ops.infrastructure.dao.po.ActivityEnforcementPO;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.AUDIT_ACTION;

/** 保存运营的持久化下架决定、执行状态及审计。 */
@Repository
public class ActivityEnforcementRepositoryAdapter implements ActivityEnforcementRepository {
    private final ActivityEnforcementDao dao;
    private final IOpsSystemDao audit;

    public ActivityEnforcementRepositoryAdapter(ActivityEnforcementDao dao, IOpsSystemDao audit) {
        this.dao = dao;
        this.audit = audit;
    }

    @Override
    public List<View> list(OpsPlatformEnum scope, String mallId, String merchantId, Type type, String keyword,
                           Instant now, int offset, int limit) {
        return dao.list(scope, mallId, merchantId, type, keyword, now, null, offset, limit)
                .stream().map(ActivityEnforcementRepositoryAdapter::viewOf).toList();
    }

    @Override
    public boolean mallBelongsToPlatform(OpsPlatformEnum scope, String mallId) {
        return dao.mallBelongsToPlatform(scope, mallId);
    }

    @Override
    public Optional<View> view(Key key) {
        return dao.list(null, key.mallId(), key.merchantId(), key.type(), null, null, key, 0, 1)
                .stream().findFirst().map(ActivityEnforcementRepositoryAdapter::viewOf);
    }

    @Override
    public Optional<Takedown> find(Key key) {
        return Optional.ofNullable(dao.find(key)).map(ActivityEnforcementRepositoryAdapter::taskOf);
    }

    @Override
    public boolean lockDirectActivity(Key key, Instant at) {
        return dao.lockDirectActivity(key, at) != null;
    }

    @Override
    @Transactional
    public <T> T withDecision(Supplier<T> change) {
        return change.get();
    }

    @Override
    public boolean isCampaignSkuTakenDown(String mallId, String merchantId, long campaignId, String skuId) {
        return dao.isCampaignSkuTakenDown(mallId, merchantId, campaignId, skuId);
    }

    @Override
    public void register(Takedown takedown) {
        if (dao.register(takedown) != 1) {
            throw new IllegalStateException("违规下架登记失败");
        }
        appendAudit(takedown.operatorId(), takedown.key(), "STARTED");
    }

    @Override
    public List<Takedown> due(Instant now, int limit) {
        return dao.due(now, limit).stream().map(ActivityEnforcementRepositoryAdapter::taskOf).toList();
    }

    @Override
    public boolean claim(Key key, Instant now, Instant leaseUntil) {
        return dao.claim(key, now, leaseUntil) == 1;
    }

    @Override
    public void retry(Key key, Instant leaseUntil, Instant retryAt) {
        dao.retry(key, leaseUntil, retryAt);
    }

    @Override
    @Transactional
    public void complete(Key key, long operatorId, Instant at) {
        if (dao.complete(key, at) == 1) {
            appendAudit(operatorId, key, "SUCCESS");
        }
    }

    private void appendAudit(long operatorId, Key key, String outcome) {
        if (audit.appendAudit(operatorId, AUDIT_ACTION, key.auditTarget(), outcome) != 1) {
            throw new IllegalStateException("违规下架审计写入失败");
        }
    }

    private static Key keyOf(ActivityEnforcementPO row) {
        return new Key(Type.valueOf(row.getType()), row.getId(), row.getCampaignId(), row.getMallId(), row.getMerchantId());
    }

    private static View viewOf(ActivityEnforcementPO row) {
        return new View(keyOf(row), row.getName(), row.getStatus(), row.getActivityId(), row.getSkuId(), row.getReason(),
                row.getOperatorId(), row.getRequestedAt(), row.getCompletedAt());
    }

    private static Takedown taskOf(ActivityEnforcementPO row) {
        return new Takedown(keyOf(row), row.getSkuId(), row.getOperatorId(), row.getReason(), row.getRequestedAt(), row.getCompletedAt());
    }
}
