package groupbuy.market.plus.infrastructure.adapter.port;

import groupbuy.market.plus.domain.trade.adapter.port.MallTradeNotificationPort;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyRetryPolicy;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.po.MallNotifyTask;
import groupbuy.market.plus.infrastructure.event.EventPublisher;
import groupbuy.market.plus.infrastructure.gateway.MallWebhookGateway;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

/** 持有事件锁直至写回发送结果，允许失败任务由补偿调度安全重试。 */
@Slf4j
@Component
public class MallTradeNotificationPortImpl implements MallTradeNotificationPort {

    private static final String HTTP_SLOT_LOCK_PREFIX = "mall_notify_http_slot:";
    private static final int HTTP_SLOTS_PER_MALL = 2;
    private static final int FINAL_ATTEMPT_RECOVERY_SECONDS = 30;
    private static final int DELIVERED = 1;
    private static final int WAITING_FOR_RETRY = 2;
    private static final int FAILED = 3;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private MallNotifyTaskDao dao;

    @Resource
    private MallWebhookGateway gateway;

    @Resource
    private EventPublisher eventPublisher;

    /** 确认任务已到期后登记本次投递，写回结果后释放锁。 */
    @Override
    public boolean deliver(String eventId) {
        if (Thread.currentThread().isInterrupted()) {
            return false;
        }
        RLock eventLock = redissonClient.getLock("notify_job_lock_key_" + eventId);
        if (!eventLock.tryLock()) {
            return false;
        }
        RLock httpSlot = null;
        boolean interruptedDuringDelivery = false;
        try {
            MallNotifyTask task = dao.findPending(eventId);
            if (task == null) {
                return false;
            }
            int previousAttempts = task.getNotifyCount();
            if (!MallNotifyRetryPolicy.hasRemainingAttempts(previousAttempts)) {
                // 最后一次投递已登记，逾期仍未写回确认时收口为失败，避免超额发送。
                if (recordResult(eventId, previousAttempts, FAILED, null)) {
                    log.warn("商城通知最后一次投递结果未写回，任务已记为失败，任务ID：{}", eventId);
                }
                return false;
            }
            if (NotifyTypeEnum.HTTP.getType().equals(task.getNotifyType())) {
                httpSlot = tryAcquireHttpSlot(task.getMallId());
                if (httpSlot == null) {
                    return false;
                }
            }
            if (Thread.currentThread().isInterrupted()) {
                return false;
            }

            Integer retryDelay = MallNotifyRetryPolicy.delayAfterFailure(previousAttempts);
            int recoveryDelay = retryDelay == null ? FINAL_ATTEMPT_RECOVERY_SECONDS : retryDelay;
            // 先登记次数和恢复时间，进程在发送或写回期间退出时也能按次数上限继续补偿。
            if (dao.startDelivery(eventId, previousAttempts, recoveryDelay) != 1) {
                return false;
            }
            boolean delivered = send(eventId, task);
            // MQ 等待确认被中断后，先写回本次尝试并释放锁，再恢复中断标记。
            interruptedDuringDelivery = Thread.interrupted();
            int currentAttempt = previousAttempts + 1;
            if (delivered) {
                return recordResult(eventId, currentAttempt, DELIVERED, null);
            }
            int failureStatus = retryDelay == null ? FAILED : WAITING_FOR_RETRY;
            recordResult(eventId, currentAttempt, failureStatus, retryDelay);
            return false;
        } finally {
            interruptedDuringDelivery |= Thread.interrupted();
            try {
                releaseLocks(httpSlot, eventLock);
            } finally {
                if (interruptedDuringDelivery) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private boolean recordResult(String eventId, int attempt, int status, Integer retryDelay) {
        if (dao.updateDelivery(eventId, attempt, status, retryDelay) == 1) {
            return true;
        }
        log.warn("商城通知写回状态已变化，任务ID：{}，投递次数：{}", eventId, attempt);
        return false;
    }

    private RLock tryAcquireHttpSlot(String mallId) {
        for (int index = 0; index < HTTP_SLOTS_PER_MALL; index++) {
            RLock slot = redissonClient.getLock(HTTP_SLOT_LOCK_PREFIX + mallId + ":" + index);
            // 立即尝试空位，持锁期间由 Redis 客户端续期，进程退出后自动释放。
            if (slot.tryLock()) {
                return slot;
            }
        }
        return null;
    }

    private void releaseLocks(RLock httpSlot, RLock eventLock) {
        try {
            if (httpSlot != null && httpSlot.isHeldByCurrentThread()) {
                httpSlot.unlock();
            }
        } finally {
            if (eventLock.isHeldByCurrentThread()) {
                eventLock.unlock();
            }
        }
    }

    private boolean send(String eventId, MallNotifyTask task) {
        try {
            if (NotifyTypeEnum.HTTP.getType().equals(task.getNotifyType())) {
                return gateway.send(task.getMallId(), eventId, task.getNotifyUrl(), task.getParameterJson(), task.getNotifyCount() + 1);
            }
            if (!NotifyTypeEnum.MQ.getType().equals(task.getNotifyType()) || task.getNotifyExchange() == null
                    || task.getNotifyExchange().isBlank() || task.getNotifyMQ() == null || task.getNotifyMQ().isBlank()) {
                log.warn("商城通知投递配置不可用，任务ID：{}", eventId);
                return false;
            }
            return eventPublisher.publish(eventId, task.getNotifyExchange(), task.getNotifyMQ(), task.getParameterJson());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("商城 MQ 通知投递被中断，任务ID：{}", eventId);
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            log.warn("商城通知投递异常，任务ID：{}，通道：{}，原因：{}",
                    eventId, task.getNotifyType(), exception.getClass().getSimpleName());
        }
        return false;
    }

}
