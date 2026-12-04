package groupbuy.market.plus.infrastructure.adapter.port;

import groupbuy.market.plus.domain.trade.adapter.port.MallTradeNotificationPort;
import groupbuy.market.plus.infrastructure.dao.MallAccessDao;
import groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.po.MallNotifyTask;
import groupbuy.market.plus.infrastructure.gateway.MallWebhookGateway;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

/** 持有事件锁直至写回发送结果，允许失败任务由补偿调度安全重试。 */
@Component
public class MallTradeNotificationPortImpl implements MallTradeNotificationPort {

    private static final int MAX_ATTEMPTS = 5;

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private MallNotifyTaskDao dao;

    @Resource
    private MallAccessDao mallAccessDao;

    @Resource
    private MallWebhookGateway gateway;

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
            String mallId = task.getMallId();
            String callbackUrl = mallAccessDao.findRegisteredCallbackUrl(mallId);
            boolean delivered = gateway.send(mallId, eventId, callbackUrl, task.getParameterJson());
            int status = delivered ? 1 : (task.getNotifyCount() + 1 >= MAX_ATTEMPTS ? 3 : 2);
            int updated = dao.updateDelivery(eventId, status);
            return delivered && updated == 1;
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
