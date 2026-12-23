package groupbuy.market.plus.infrastructure.adapter.port;

import groupbuy.market.plus.domain.trade.adapter.port.MallTradeNotificationPort;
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

    private static final int MAX_ATTEMPTS = 5;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private MallNotifyTaskDao dao;

    @Resource
    private MallWebhookGateway gateway;

    @Resource
    private EventPublisher eventPublisher;

    @Override
    public boolean deliver(String eventId) {
        RLock lock = redissonClient.getLock("notify_job_lock_key_" + eventId);
        if (!lock.tryLock()) {
            return false;
        }
        try {
            MallNotifyTask task = dao.findPending(eventId);
            if (task == null) {
                return false;
            }
            boolean delivered = send(eventId, task);
            int status = delivered ? 1 : (task.getNotifyCount() + 1 >= MAX_ATTEMPTS ? 3 : 2);
            int updated = dao.updateDelivery(eventId, status);
            return delivered && updated == 1;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private boolean send(String eventId, MallNotifyTask task) {
        if (NotifyTypeEnum.HTTP.getType().equals(task.getNotifyType())) {
            return gateway.send(task.getMallId(), eventId, task.getNotifyUrl(), task.getParameterJson());
        }
        if (!NotifyTypeEnum.MQ.getType().equals(task.getNotifyType()) || task.getNotifyExchange() == null
                || task.getNotifyExchange().isBlank() || task.getNotifyMQ() == null || task.getNotifyMQ().isBlank()) {
            log.warn("商城通知投递配置不可用，任务ID：{}", eventId);
            return false;
        }
        try {
            return eventPublisher.publish(eventId, task.getNotifyExchange(), task.getNotifyMQ(), task.getParameterJson());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("商城 MQ 通知投递被中断，任务ID：{}", eventId);
        } catch (ExecutionException | TimeoutException | RuntimeException exception) {
            log.warn("商城 MQ 通知投递异常，任务ID：{}，原因：{}", eventId, exception.getClass().getSimpleName());
        }
        return false;
    }

}
