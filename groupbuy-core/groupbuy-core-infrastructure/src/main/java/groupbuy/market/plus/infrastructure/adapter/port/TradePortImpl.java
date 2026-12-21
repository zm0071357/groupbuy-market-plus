package groupbuy.market.plus.infrastructure.adapter.port;

import groupbuy.market.plus.domain.trade.adapter.port.TradePort;
import groupbuy.market.plus.domain.trade.model.entity.NotifyTaskEntity;
import groupbuy.market.plus.domain.trade.model.valobj.NofifyStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.infrastructure.dao.NotifyTaskDao;
import groupbuy.market.plus.infrastructure.event.EventPublisher;
import groupbuy.market.plus.infrastructure.gateway.NotifyTaskServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

@Slf4j
@Service
public class TradePortImpl implements TradePort {

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private NotifyTaskDao notifyTaskDao;

    @Resource
    private NotifyTaskServiceImpl notifyTaskServiceImpl;

    @Resource
    private EventPublisher eventPublisher;

    @Override
    public void groupBuyNotify(NotifyTaskEntity notifyTaskEntity, BiConsumer<String, Integer> recordResult) {
        String taskId = notifyTaskEntity.getTaskId();
        RLock lock = redissonClient.getLock(notifyTaskEntity.lockKey());
        try {
            if (!lock.tryLock(3, 0, TimeUnit.SECONDS)) {
                return;
            }
        } catch (InterruptedException e) {
            // 未持锁时跳过本轮，由后续补偿处理。
            Thread.currentThread().interrupt();
            log.warn("等待回调任务锁时被中断，任务ID：{}", taskId, e);
            return;
        } catch (RuntimeException e) {
            log.error("获取回调任务锁失败，任务ID：{}", taskId, e);
            return;
        }

        try {
            Integer notifyCount;
            try {
                notifyCount = notifyTaskDao.getPendingNotifyCount(taskId);
            } catch (RuntimeException e) {
                log.error("读取回调任务失败，任务ID：{}", taskId, e);
                return;
            }
            if (notifyCount == null) {
                log.info("回调任务已结束或不存在，任务ID：{}", taskId);
                return;
            }
            String status = sendNotify(notifyTaskEntity);
            // 写回异常继续向上抛出，避免把发送成功后的落库失败当作发送失败。
            recordResult.accept(status, notifyCount);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private String sendNotify(NotifyTaskEntity task) {
        try {
            if (NotifyTypeEnum.HTTP.equals(task.getNotifyTypeEnum())) {
                return notifyTaskServiceImpl.notify(task.getNotifyUrl(), task.getParameterJson());
            }
            boolean delivered = eventPublisher.publish(task.getTaskId(), task.getNotifyMQ(), task.getParameterJson());
            return delivered ? NofifyStatusEnum.SUCCESS.getStatus() : NofifyStatusEnum.FAIL.getStatus();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("回调投递被中断，任务ID：{}", task.getTaskId(), e);
        } catch (Exception e) {
            log.error("回调任务执行异常，任务ID：{}", task.getTaskId(), e);
        }
        return NofifyStatusEnum.FAIL.getStatus();
    }

}
