package groupbuy.ops.cases.shop.onboarding.impl;

import groupbuy.ops.cases.shop.onboarding.IShopNotificationCaseService;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopNotificationDeliveryPort;
import groupbuy.ops.domain.shop.onboarding.adapter.repository.IShopNotificationRepository;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopNotificationVO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/** 先认领任务再发送，由各自渠道的结果驱动补偿。 */
@Slf4j
@Service
public class ShopNotificationCaseService implements IShopNotificationCaseService {

    private static final int MAX_ATTEMPTS = 8;
    private static final int BATCH_SIZE = 20;

    @Resource
    private IShopNotificationRepository notifications;
    @Resource
    private IShopNotificationDeliveryPort delivery;

    @Override
    public void retryDue() {
        Instant now = Instant.now();
        for (ShopNotificationVO task : notifications.due(now, MAX_ATTEMPTS, BATCH_SIZE)) {
            try {
                deliverOne(task);
            } catch (RuntimeException failure) {
                log.error("商铺通知状态写回失败，任务编号={}，异常类型={}", task.id(), failure.getClass().getSimpleName());
            }
        }
    }

    private void deliverOne(ShopNotificationVO task) {
        String leaseId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        if (!notifications.claim(task.id(), leaseId, now, now.plusSeconds(60), task.attempts(), MAX_ATTEMPTS)) {
            return;
        }
        try {
            delivery.send(task);
        } catch (RuntimeException failure) {
            int attempts = task.attempts() + 1;
            Instant failedAt = Instant.now();
            long delay = 15L << (attempts - 1);
            notifications.fail(task.id(), leaseId, failedAt.plusSeconds(delay), attempts >= MAX_ATTEMPTS, failedAt);
            log.warn("商铺通知未确认，事件编号={}，渠道={}，尝试次数={}，异常类型={}", task.eventId(),
                    task.channel(), attempts, failure.getClass().getSimpleName());
            return;
        }
        if (!notifications.succeed(task.id(), leaseId, Instant.now())) {
            log.warn("商铺通知已发送但租约变化，事件编号={}，渠道={}", task.eventId(), task.channel());
        }
    }
}
