package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.service.task.TaskServiceImpl;
import groupbuy.market.plus.domain.trade.model.entity.NotifyTaskEntity;
import groupbuy.market.plus.domain.trade.model.valobj.NofifyStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.infrastructure.adapter.port.TradePortImpl;
import groupbuy.market.plus.infrastructure.dao.NotifyTaskDao;
import groupbuy.market.plus.infrastructure.event.EventPublisher;
import groupbuy.market.plus.infrastructure.gateway.NotifyTaskServiceImpl;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiConsumer;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 回调端口单元测试 - 防重复回调
 */
@RunWith(MockitoJUnitRunner.class)
public class TradePortImplUnitTest {

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RLock lock;

    @Mock
    private NotifyTaskDao notifyTaskDao;

    @Mock
    private NotifyTaskServiceImpl notifyTaskServiceImpl;

    @Mock
    private BiConsumer<String, Integer> recordResult;

    @Mock
    private EventPublisher eventPublisher;

    @InjectMocks
    private TradePortImpl tradePort;

    private final NotifyTaskEntity task = NotifyTaskEntity.builder()
            .taskId("TEAM12345678_1")
            .teamId("TEAM12345678")
            .notifyTypeEnum(NotifyTypeEnum.HTTP)
            .notifyUrl("http://127.0.0.1/notify")
            .notifyCount(0)
            .parameterJson("{}")
            .build();

    @Before
    public void setUp() throws Exception {
        when(redissonClient.getLock(task.lockKey())).thenReturn(lock);
        when(lock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
    }

    @Test
    public void compensationCannotResendTaskWhileSuccessfulDeliveryIsBeingRecorded() throws Exception {
        TradeRepository repository = mock(TradeRepository.class);
        TaskServiceImpl taskService = new TaskServiceImpl();
        ReflectionTestUtils.setField(taskService, "tradeRepository", repository);
        ReflectionTestUtils.setField(taskService, "tradePort", tradePort);
        when(repository.getUnNotifyTeamSuccessTask()).thenReturn(List.of(task));
        AtomicInteger storedStatus = new AtomicInteger();
        AtomicInteger statusUpdates = new AtomicInteger();
        when(notifyTaskDao.getPendingNotifyCount(task.getTaskId()))
                .thenAnswer(invocation -> storedStatus.get() == 0 ? 0 : null);
        when(notifyTaskServiceImpl.notify(task.getNotifyUrl(), task.getParameterJson()))
                .thenReturn(NofifyStatusEnum.SUCCESS.getStatus());

        ReentrantLock taskLock = new ReentrantLock();
        when(lock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenAnswer(invocation -> taskLock.tryLock());
        when(lock.isHeldByCurrentThread()).thenAnswer(invocation -> taskLock.isHeldByCurrentThread());
        doAnswer(invocation -> {
            taskLock.unlock();
            return null;
        }).when(lock).unlock();

        CountDownLatch recordingSuccess = new CountDownLatch(1);
        CountDownLatch commitSuccess = new CountDownLatch(1);
        when(repository.updateNotifyTaskSuccess(task.getTaskId())).thenAnswer(invocation -> {
            if (statusUpdates.incrementAndGet() == 1) {
                recordingSuccess.countDown();
                Assert.assertTrue("等待测试放行状态写回超时", commitSuccess.await(5, TimeUnit.SECONDS));
            }
            storedStatus.set(1);
            return 1;
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> immediate = executor.submit(() -> taskService.execNotifyJob(task));
            Assert.assertTrue("即时回调未进入状态写回", recordingSuccess.await(5, TimeUnit.SECONDS));
            Future<?> compensation = executor.submit(taskService::execTeamSuccessNotifyJob);
            compensation.get(5, TimeUnit.SECONDS);
            commitSuccess.countDown();
            immediate.get(5, TimeUnit.SECONDS);
            Assert.assertFalse("状态提交后必须释放任务锁", taskLock.isLocked());
            taskService.execTeamSuccessNotifyJob();
            verify(notifyTaskServiceImpl, times(1)).notify(task.getNotifyUrl(), task.getParameterJson());
            Assert.assertEquals(1, statusUpdates.get());
        } finally {
            commitSuccess.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    public void completedOrMissingTaskIsSkipped() throws Exception {
        when(notifyTaskDao.getPendingNotifyCount(task.getTaskId())).thenReturn(null);

        tradePort.groupBuyNotify(task, recordResult);

        verifyNoInteractions(recordResult);
        verify(notifyTaskServiceImpl, never()).notify(anyString(), anyString());
        verify(lock).unlock();
    }

    @Test
    public void test_notSuccess_doNotify() throws Exception {
        when(notifyTaskDao.getPendingNotifyCount(task.getTaskId())).thenReturn(2);
        when(notifyTaskServiceImpl.notify(task.getNotifyUrl(), task.getParameterJson())).thenReturn(NofifyStatusEnum.SUCCESS.getStatus());

        tradePort.groupBuyNotify(task, recordResult);

        verify(recordResult).accept(NofifyStatusEnum.SUCCESS.getStatus(), 2);
        verify(notifyTaskServiceImpl).notify(task.getNotifyUrl(), task.getParameterJson());
    }

    /**
     * 回调本身抛异常时返回失败，且不能给当前线程设置中断标记
     */
    @Test
    public void test_notifyException_notInterruptThread() throws Exception {
        when(notifyTaskDao.getPendingNotifyCount(task.getTaskId())).thenReturn(0);
        when(notifyTaskServiceImpl.notify(task.getNotifyUrl(), task.getParameterJson())).thenThrow(new RuntimeException("connect timed out"));

        tradePort.groupBuyNotify(task, recordResult);

        verify(recordResult).accept(NofifyStatusEnum.FAIL.getStatus(), 0);
        Assert.assertFalse("回调异常不应设置线程中断标记", Thread.interrupted());
    }

    @Test
    public void publishConfirmTimeoutLeavesTaskRetryable() throws Exception {
        task.setNotifyTypeEnum(NotifyTypeEnum.MQ);
        task.setNotifyMQ("topic.team_success");
        when(eventPublisher.publish(task.getTaskId(), task.getNotifyMQ(), task.getParameterJson()))
                .thenThrow(new TimeoutException());

        when(notifyTaskDao.getPendingNotifyCount(task.getTaskId())).thenReturn(0);

        tradePort.groupBuyNotify(task, recordResult);

        verify(recordResult).accept(NofifyStatusEnum.FAIL.getStatus(), 0);
        verify(lock).unlock();
    }

    @Test
    public void pendingTaskReadFailureSkipsDeliveryWithoutCountingAnAttempt() {
        when(notifyTaskDao.getPendingNotifyCount(task.getTaskId()))
                .thenThrow(new IllegalStateException("读取回调任务失败"));

        tradePort.groupBuyNotify(task, recordResult);

        verifyNoInteractions(notifyTaskServiceImpl, eventPublisher, recordResult);
        verify(lock).unlock();
    }

    @Test
    public void completedDeliveryWriteFailurePropagatesAndReleasesLock() {
        when(notifyTaskDao.getPendingNotifyCount(task.getTaskId())).thenReturn(0);
        when(notifyTaskServiceImpl.notify(task.getNotifyUrl(), task.getParameterJson()))
                .thenReturn(NofifyStatusEnum.SUCCESS.getStatus());
        IllegalStateException writeFailure = new IllegalStateException("回调状态写回失败");
        doThrow(writeFailure).when(recordResult).accept(NofifyStatusEnum.SUCCESS.getStatus(), 0);

        IllegalStateException actual = Assert.assertThrows(IllegalStateException.class,
                () -> tradePort.groupBuyNotify(task, recordResult));

        Assert.assertSame(writeFailure, actual);
        verify(lock).unlock();
        verify(recordResult).accept(NofifyStatusEnum.SUCCESS.getStatus(), 0);
        verifyNoMoreInteractions(recordResult);
    }

    /**
     * 等待锁被中断时跳过任务，并恢复中断标记
     */
    @Test
    public void test_lockInterrupted_restoreInterrupt() throws Exception {
        when(lock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenThrow(new InterruptedException());

        tradePort.groupBuyNotify(task, recordResult);

        verifyNoInteractions(recordResult);
        // Thread.interrupted() 会同时清除中断标记，避免影响后续测试
        Assert.assertTrue("等待锁被中断时应恢复中断标记", Thread.interrupted());
    }

}
