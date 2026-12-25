package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopApplicationRepository;
import groupbuy.ops.domain.shop.onboarding.model.entity.ShopOnboardingApplicationEntity;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationDetailsVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationStatusEnum;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import groupbuy.ops.infrastructure.dao.IShopApplicationDao;
import groupbuy.ops.infrastructure.dao.po.ShopAccountPO;
import groupbuy.ops.infrastructure.dao.po.ShopApplicationPO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** 持久化申请、商铺账号及审核历史，沿用运营审计表。 */
@Repository
public class ShopApplicationRepository implements IShopApplicationRepository {
    @Resource private IShopApplicationDao dao;
    @Resource private IOpsSystemDao auditDao;

    @Override
    public Optional<Submission> findSubmission(String mallId, String key) {
        return Optional.ofNullable(dao.findSubmission(mallId, key))
                .map(row -> new Submission(row.submissionFingerprint(), restore(row)));
    }

    @Override
    public boolean insert(String mallId, String externalShopId, String key, String fingerprint,
                          ShopApplicationDetailsVO details) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        var proposed = new ShopApplicationPO(0, mallId, externalShopId, fingerprint, details.shopName(), details.phone(),
                details.email(), ShopApplicationStatusEnum.PENDING_REVIEW, 0, null, null, now, now);
        try {
            if (dao.insert(proposed, key) != 1) {
                throw new IllegalStateException("新增商铺申请失败");
            }
            return true;
        } catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    @Override
    public Optional<ShopOnboardingApplicationEntity> find(long id, String mallId) {
        return Optional.ofNullable(dao.find(id, mallId, false)).map(this::restore);
    }

    @Override
    public List<ShopOnboardingApplicationEntity> list(ShopApplicationStatusEnum status, long afterId, int limit) {
        return dao.list(status, afterId, limit).stream().map(this::restore).toList();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public <T> T withLockedApplication(long id, String mallId, Function<ShopOnboardingApplicationEntity, T> operation) {
        var row = dao.find(id, mallId, true);
        if (row == null) {
            throw new OpsException(OpsErrorCodeEnum.NOT_FOUND);
        }
        return operation.apply(restore(row));
    }

    @Override
    public void updateResubmitted(ShopOnboardingApplicationEntity application, long expectedVersion) {
        update(toRow(application), expectedVersion, ShopApplicationStatusEnum.REJECTED);
    }

    @Override
    public long createShopAccount(ShopOnboardingApplicationEntity application) {
        var account = new ShopAccountPO(application.getMallId(), application.getExternalShopId(),
                application.getDetails().shopName(), Instant.now().truncatedTo(ChronoUnit.MILLIS));
        if (dao.insertShopAccount(account) != 1 || account.getId() == null) {
            throw new IllegalStateException("新增商铺经营账号失败");
        }
        return account.getId();
    }

    @Override
    public void saveReview(ShopOnboardingApplicationEntity application, long expectedVersion, long actorId) {
        ShopApplicationPO row = toRow(application);
        update(row, expectedVersion, ShopApplicationStatusEnum.PENDING_REVIEW);
        boolean opened = application.getStatus() == ShopApplicationStatusEnum.OPENED;
        if (dao.insertReview(row, actorId, opened ? "APPROVED" : "REJECTED") != 1) {
            throw new IllegalStateException("新增商铺申请审核历史失败");
        }
        String action = opened ? "APPROVE_SHOP_APPLICATION" : "REJECT_SHOP_APPLICATION";
        if (auditDao.appendAudit(actorId, action, Long.toString(row.id()), "SUCCESS") != 1) {
            throw new IllegalStateException("新增商铺申请运营审计失败");
        }
    }

    private void update(ShopApplicationPO row, long expectedVersion, ShopApplicationStatusEnum expectedStatus) {
        if (dao.update(row, expectedVersion, expectedStatus) != 1) {
            throw new OpsException(OpsErrorCodeEnum.CONFLICT, "申请状态或版本已变更，请刷新后重试");
        }
    }

    private ShopOnboardingApplicationEntity restore(ShopApplicationPO row) {
        var details = new ShopApplicationDetailsVO(row.shopName(), row.phone(), row.email());
        return new ShopOnboardingApplicationEntity(row.id(), row.mallId(), row.externalShopId(), details, row.status(),
                row.version(), row.rejectionReason(), row.shopAccountId(), row.createdAt(), row.updatedAt());
    }

    private ShopApplicationPO toRow(ShopOnboardingApplicationEntity application) {
        var details = application.getDetails();
        return new ShopApplicationPO(application.getApplicationId(), application.getMallId(), application.getExternalShopId(),
                null, details.shopName(), details.phone(), details.email(), application.getStatus(), application.getVersion(),
                application.getRejectionReason(), application.getShopAccountId(), application.getCreatedAt(), application.getUpdatedAt());
    }
}
