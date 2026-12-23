package groupbuy.market.plus.trigger.job;

import groupbuy.market.plus.cases.ITeamTimeoutCaseService;
import groupbuy.market.plus.types.common.GroupBuyConstants;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class TeamTimeOutRefundJob {

    @Resource
    private ITeamTimeoutCaseService teamTimeoutCaseService;

    @Resource
    private RedissonClient redissonClient;

    /**
     * 定时任务 - 拼团超时进行退单
     */
    @Scheduled(cron = "${groupbuy.team-timeout.cron:0/10 * * * * ?}")
    public void exec() {
        // 加锁 - 部署多个应用时可能会同时执行，需要加上分布式锁，谁先抢占到谁先执行
        RLock lock = redissonClient.getLock(GroupBuyConstants.TeamTimeoutRefundJobLock);
        boolean acquired = false;
        try {
            // 省略固定租期，由 Redisson 看门狗在任务执行期间自动续期。
            acquired = lock.tryLock(3, TimeUnit.SECONDS);
            if (!acquired) {
                log.info("获取锁失败：{}，此时有其他应用在执行拼团超时进行退单任务，等待", GroupBuyConstants.TeamTimeoutRefundJobLock);
                return;
            }
            log.info("获取锁成功：{}，定时任务 - 执行拼团超时失败进行退单任务开始", GroupBuyConstants.TeamTimeoutRefundJobLock);
            teamTimeoutCaseService.processTimeoutTeams(lock::isHeldByCurrentThread);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("拼团超时退单任务已中断", exception);
        } catch (RuntimeException e) {
            log.error("定时任务 - 执行拼团超时进行退单任务失败", e);
        } finally {
            // 检查锁是否被任何线程持有以及是否被当前线程持有 - 释放锁
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}
