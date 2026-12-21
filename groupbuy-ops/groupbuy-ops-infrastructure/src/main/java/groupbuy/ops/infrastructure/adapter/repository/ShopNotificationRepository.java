package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopNotificationOutbox;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopNotificationRepository;
import groupbuy.ops.domain.shop.onboarding.model.entity.ShopOnboardingApplicationEntity;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationChannelEnum;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationVO;
import groupbuy.ops.infrastructure.dao.IShopNotificationDao;
import groupbuy.ops.infrastructure.dao.po.ShopNotificationPO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationChannelEnum.CALLBACK;
import static groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationChannelEnum.EMAIL;

/** 在审核事务内存储待发通知，独立管理各渠道的投递状态。 */
@Repository
public class ShopNotificationRepository implements IShopNotificationOutbox, IShopNotificationRepository {

    @Resource
    private IShopNotificationDao dao;

    @Override
    public void recordReview(ShopOnboardingApplicationEntity application) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("商铺通知必须随审核事务写入");
        }
        String eventId = UUID.randomUUID().toString();
        insert(application, eventId, CALLBACK, null);
        if (application.getShopAccountId() != null) {
            insert(application, eventId, EMAIL, application.getDetails().email());
        }
    }

    private void insert(ShopOnboardingApplicationEntity application, String eventId,
                        ShopNotificationChannelEnum channel, String email) {
        if (dao.insert(new ShopNotificationPO(0, eventId, application.getApplicationId(), application.getVersion(),
                application.getMallId(), application.getExternalShopId(), application.getShopAccountId(),
                application.getDetails().shopName(), email, application.getStatus().name(),
                application.getRejectionReason(), channel.name(), 0, application.getUpdatedAt())) != 1) {
            throw new IllegalStateException("商铺通知任务写入失败");
        }
    }

    @Override
    public List<ShopNotificationVO> due(Instant now, int maxAttempts, int limit) {
        return dao.due(now, maxAttempts, limit).stream().map(row -> new ShopNotificationVO(row.id(), row.eventId(),
                row.applicationId(), row.applicationVersion(), row.mallId(), row.externalShopId(),
                row.shopAccountId(), row.shopName(), row.email(), row.result(), row.rejectionReason(),
                ShopNotificationChannelEnum.valueOf(row.channel()), row.attempts(), row.occurredAt())).toList();
    }

    @Override
    public boolean claim(long id, String leaseId, Instant now, Instant leaseUntil, int expectedAttempts, int maxAttempts) {
        return dao.claim(id, leaseId, now, leaseUntil, expectedAttempts, maxAttempts) == 1;
    }

    @Override
    public boolean succeed(long id, String leaseId, Instant now) {
        return dao.succeed(id, leaseId, now) == 1;
    }

    @Override
    public boolean fail(long id, String leaseId, Instant nextAttempt, boolean terminal, Instant now) {
        return dao.fail(id, leaseId, nextAttempt, terminal, now) == 1;
    }
}
