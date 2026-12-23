package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.cases.ITeamTimeoutCaseService;
import groupbuy.market.plus.trigger.job.TeamTimeOutRefundJob;
import groupbuy.market.plus.types.common.GroupBuyConstants;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 校验拼团超时定时任务的调度频率及多实例执行边界。
 */
@RunWith(MockitoJUnitRunner.class)
public class TeamTimeOutRefundJobUnitTest {

    @Mock
    private ITeamTimeoutCaseService teamTimeoutCaseService;

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RLock lock;

    @InjectMocks
    private TeamTimeOutRefundJob job;

    @Test
    public void defaultCronRunsEveryTenSeconds() throws Exception {
        String cron = TeamTimeOutRefundJob.class.getMethod("exec").getAnnotation(Scheduled.class).cron();
        CronExpression cronExpression = CronExpression.parse(cron.substring(cron.indexOf(':') + 1, cron.length() - 1));

        LocalDateTime time = LocalDateTime.of(2026, 10, 27, 10, 0, 0);
        LocalDateTime next1 = cronExpression.next(time);
        LocalDateTime next2 = cronExpression.next(next1);
        LocalDateTime next3 = cronExpression.next(next2);

        Assert.assertEquals(LocalDateTime.of(2026, 10, 27, 10, 0, 10), next1);
        Assert.assertEquals(Duration.ofSeconds(10), Duration.between(next1, next2));
        Assert.assertEquals(Duration.ofSeconds(10), Duration.between(next2, next3));
    }

    @Test
    public void test_caseRunsUnderLockAndFailureReleasesLock() throws Exception {
        when(redissonClient.getLock(GroupBuyConstants.TeamTimeoutRefundJobLock)).thenReturn(lock);
        when(lock.tryLock(3, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        doThrow(new IllegalStateException("超时处理失败")).when(teamTimeoutCaseService).processTimeoutTeams(any(BooleanSupplier.class));

        job.exec();

        InOrder order = inOrder(lock, teamTimeoutCaseService);
        order.verify(lock).tryLock(3, TimeUnit.SECONDS);
        order.verify(teamTimeoutCaseService).processTimeoutTeams(any(BooleanSupplier.class));
        order.verify(lock).unlock();
    }

    @Test
    public void test_lockUnavailable_skipsCase() throws Exception {
        when(redissonClient.getLock(GroupBuyConstants.TeamTimeoutRefundJobLock)).thenReturn(lock);
        when(lock.tryLock(3, TimeUnit.SECONDS)).thenReturn(false);

        job.exec();

        verifyNoInteractions(teamTimeoutCaseService);
    }

}
