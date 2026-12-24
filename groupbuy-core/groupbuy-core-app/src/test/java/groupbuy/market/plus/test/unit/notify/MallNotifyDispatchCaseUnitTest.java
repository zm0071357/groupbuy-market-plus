package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.cases.trade.MallNotifyDispatchCaseService;
import groupbuy.market.plus.config.MallNotifyExecutorConfig;
import groupbuy.market.plus.domain.trade.adapter.port.MallTradeNotificationPort;
import groupbuy.market.plus.domain.trade.adapter.repository.MallTradeNotificationRepository;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyCandidateVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertTrue;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 验证两路调度、商城游标和线程池拒绝后的继续扫描。 */
public class MallNotifyDispatchCaseUnitTest {

    private final MallTradeNotificationRepository repository = mock(MallTradeNotificationRepository.class);
    private final MallTradeNotificationPort port = mock(MallTradeNotificationPort.class);
    private final Executor httpExecutor = mock(Executor.class);
    private final Executor mqExecutor = mock(Executor.class);
    private final MallNotifyDispatchCaseService service = new MallNotifyDispatchCaseService();

    public MallNotifyDispatchCaseUnitTest() {
        ReflectionTestUtils.setField(service, "repository", repository);
        ReflectionTestUtils.setField(service, "port", port);
        ReflectionTestUtils.setField(service, "httpExecutor", httpExecutor);
        ReflectionTestUtils.setField(service, "mqExecutor", mqExecutor);
    }

    @Test
    public void selectsEachChannelSeparatelyAndDoesNotSendOnTheScannerThread() {
        var malls = List.of("mall-a", "mall-c");
        when(repository.listDispatchMalls(eq(""), anyInt())).thenReturn(malls);
        when(repository.listPending(eq(NotifyTypeEnum.HTTP), eq(malls), anyInt()))
                .thenReturn(List.of(new MallNotifyCandidateVO("mall-a", "http-a")));
        when(repository.listPending(eq(NotifyTypeEnum.MQ), eq(malls), anyInt()))
                .thenReturn(List.of(new MallNotifyCandidateVO("mall-c", "mq-c")));

        service.dispatchHttp();
        service.dispatchMq();

        verifyNoInteractions(port);
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(mqExecutor).execute(task.capture());
        task.getValue().run();
        verify(port).deliver("mq-c");
        verify(port, never()).deliver("http-a");
        verify(httpExecutor).execute(task.capture());
        task.getValue().run();
        verify(port).deliver("http-a");
    }

    @Test
    public void slowHttpDoesNotBlockAnotherMallOrTheMqChannel() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch otherDeliveries = new CountDownLatch(2);
        var firstPage = List.of("mall-a", "mall-c");
        var secondPage = List.of("mall-b");
        when(repository.listDispatchMalls(eq(""), anyInt())).thenReturn(firstPage);
        when(repository.listDispatchMalls(eq("mall-c"), anyInt())).thenReturn(secondPage);
        when(repository.listPending(eq(NotifyTypeEnum.HTTP), eq(firstPage), anyInt()))
                .thenReturn(List.of(new MallNotifyCandidateVO("mall-a", "http-a")));
        when(repository.listPending(eq(NotifyTypeEnum.HTTP), eq(secondPage), anyInt()))
                .thenReturn(List.of(new MallNotifyCandidateVO("mall-b", "http-b")));
        when(repository.listPending(eq(NotifyTypeEnum.MQ), eq(firstPage), anyInt()))
                .thenReturn(List.of(new MallNotifyCandidateVO("mall-c", "mq-c")));
        when(port.deliver("http-a")).thenAnswer(call -> {
            started.countDown();
            return release.await(10, TimeUnit.SECONDS);
        });
        when(port.deliver("http-b")).thenAnswer(call -> {
            otherDeliveries.countDown();
            return true;
        });
        when(port.deliver("mq-c")).thenAnswer(call -> {
            otherDeliveries.countDown();
            return true;
        });

        try (var context = new AnnotationConfigApplicationContext(MallNotifyExecutorConfig.class)) {
            ReflectionTestUtils.setField(service, "httpExecutor", context.getBean("mallNotifyHttpExecutor", Executor.class));
            ReflectionTestUtils.setField(service, "mqExecutor", context.getBean("mallNotifyMqExecutor", Executor.class));
            try {
                service.dispatchHttp();
                assertTrue(started.await(5, TimeUnit.SECONDS));
                service.dispatchHttp();
                service.dispatchMq();
                assertTrue(otherDeliveries.await(5, TimeUnit.SECONDS));
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    public void rejectedCandidateIsLeftPendingAndNextScanResumesAfterLastSubmittedMall() {
        var mallA = new MallNotifyCandidateVO("mall-a", "http-a");
        var mallB = new MallNotifyCandidateVO("mall-b", "http-b");
        var firstPage = List.of("mall-a", "mall-b");
        var secondPage = List.of("mall-b");
        when(repository.listDispatchMalls(eq(""), anyInt())).thenReturn(firstPage);
        when(repository.listDispatchMalls(eq("mall-a"), anyInt())).thenReturn(secondPage);
        when(repository.listPending(eq(NotifyTypeEnum.HTTP), eq(firstPage), anyInt()))
                .thenReturn(List.of(mallA, mallB));
        when(repository.listPending(eq(NotifyTypeEnum.HTTP), eq(secondPage), anyInt()))
                .thenReturn(List.of(mallB));
        doNothing().doThrow(new RejectedExecutionException()).doNothing().when(httpExecutor).execute(any());

        service.dispatchHttp();
        service.dispatchHttp();

        verify(httpExecutor, times(3)).execute(any());
        verify(repository).listDispatchMalls(eq("mall-a"), anyInt());
        verifyNoInteractions(port, mqExecutor);
    }

    @Test
    public void advancesPastAPageWithoutDueTasks() {
        when(repository.listDispatchMalls(eq(""), anyInt())).thenReturn(List.of("mall-a"));
        when(repository.listDispatchMalls(eq("mall-a"), anyInt())).thenReturn(List.of("mall-b"));
        when(repository.listPending(eq(NotifyTypeEnum.HTTP), eq(List.of("mall-b")), anyInt()))
                .thenReturn(List.of(new MallNotifyCandidateVO("mall-b", "http-b")));

        service.dispatchHttp();
        service.dispatchHttp();

        verify(httpExecutor).execute(any());
        verify(repository).listDispatchMalls(eq("mall-a"), anyInt());
    }
}
