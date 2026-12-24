package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.cases.IMallNotifyDispatchCaseService;
import groupbuy.market.plus.trigger.job.notify.MallTradeNotifyJob;
import org.junit.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 验证两路扫描互不等待，以及发送池满时跳过扫描。 */
public class MallTradeNotifyJobUnitTest {

    private final IMallNotifyDispatchCaseService service = mock(IMallNotifyDispatchCaseService.class);
    private final ThreadPoolTaskExecutor http = mock(ThreadPoolTaskExecutor.class);
    private final ThreadPoolTaskExecutor mq = mock(ThreadPoolTaskExecutor.class);
    private final MallTradeNotifyJob job = new MallTradeNotifyJob();

    public MallTradeNotifyJobUnitTest() {
        ReflectionTestUtils.setField(job, "service", service);
        ReflectionTestUtils.setField(job, "httpExecutor", http);
        ReflectionTestUtils.setField(job, "mqExecutor", mq);
        ReflectionTestUtils.setField(job, "delayMillis", 10_000L);
        when(http.getMaxPoolSize()).thenReturn(1);
        when(mq.getMaxPoolSize()).thenReturn(1);
    }

    @Test
    public void scansMqWhileTheHttpScanIsWaitingForTheDatabase() throws Exception {
        CountDownLatch httpStarted = new CountDownLatch(1);
        CountDownLatch releaseHttp = new CountDownLatch(1);
        CountDownLatch mqScanned = new CountDownLatch(1);
        doAnswer(call -> {
            httpStarted.countDown();
            releaseHttp.await(10, TimeUnit.SECONDS);
            return null;
        }).when(service).dispatchHttp();
        doAnswer(call -> {
            mqScanned.countDown();
            return null;
        }).when(service).dispatchMq();

        job.start();
        try {
            assertTrue(httpStarted.await(5, TimeUnit.SECONDS));
            assertTrue(mqScanned.await(5, TimeUnit.SECONDS));
        } finally {
            releaseHttp.countDown();
            job.stop();
        }
    }

    @Test
    public void doesNotScanTheChannelWhenAllItsWorkersAreBusy() {
        when(http.getActiveCount()).thenReturn(1);
        job.dispatchHttp();
        job.dispatchMq();

        verify(service, never()).dispatchHttp();
        verify(service).dispatchMq();
    }
}
