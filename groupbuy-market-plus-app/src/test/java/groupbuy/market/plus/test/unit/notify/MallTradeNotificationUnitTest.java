package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.MallTradeNotificationRepository;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallTradeEventVO;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.infrastructure.adapter.port.MallTradeNotificationPortImpl;
import groupbuy.market.plus.infrastructure.dao.MallAccessDao;
import groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.po.MallNotifyTask;
import groupbuy.market.plus.infrastructure.gateway.MallWebhookGateway;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.*;

public class MallTradeNotificationUnitTest {
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "merchant-a");
    private static final String EVENT_ID = "MALL_REFUND:ORDER1";

    @Test
    public void eventTypesAndRefundRequestIdUseStableOwnership() {
        MallTradeNotificationRepository repository = mock(MallTradeNotificationRepository.class);
        MallTradeNotificationService service = service(repository);
        service.enqueueTeamCompleted(OWNER, 1L, "TEAM1", List.of("order1", "order2"));
        service.enqueueOrderClose(OWNER, 1L, "TEAM1", "ORDER1", "order1");
        service.enqueueOrderRefund(OWNER, 1L, "TEAM1", "ORDER1", "order1", new BigDecimal("79.00"));

        ArgumentCaptor<MallTradeEventVO> events = ArgumentCaptor.forClass(MallTradeEventVO.class);
        verify(repository, times(3)).enqueue(events.capture());
        MallTradeEventVO refund = events.getAllValues().get(2);
        assertEquals(EVENT_ID, refund.eventId());
        assertEquals(EVENT_ID, refund.refundRequestId());
        assertEquals("mall-a", refund.mallId());
        assertEquals("merchant-a", refund.merchantId());
        assertEquals(new BigDecimal("79.00"), refund.refundAmount());
        assertEquals(MallTradeEventVO.Type.TEAM_COMPLETED, events.getAllValues().get(0).type());
        assertEquals(MallTradeEventVO.Type.ORDER_CLOSE_REQUIRED, events.getAllValues().get(1).type());
    }

    @Test
    public void allowsIdenticalRefundResultAndRejectsConflictingOrForeignResult() {
        MallTradeNotificationRepository repository = mock(MallTradeNotificationRepository.class);
        MallTradeNotificationService service = service(repository);
        Instant completedAt = Instant.parse("2026-01-01T10:00:00Z");
        MallRefundResultVO stored = new MallRefundResultVO("SUCCEEDED", "R1", completedAt);
        when(repository.findRefund(OWNER, "same-order", EVENT_ID)).thenReturn(stored);

        service.reportRefundResult(OWNER, "same-order", EVENT_ID, "SUCCEEDED", "R1", completedAt);
        AppException conflict = assertThrows(AppException.class, () ->
                service.reportRefundResult(OWNER, "same-order", EVENT_ID, "SUCCEEDED", "R2", completedAt));
        assertEquals("E0014", conflict.getCode());

        ActivityOwnerVO foreign = ActivityOwnerVO.merchant("mall-b", "merchant-a");
        AppException unknown = assertThrows(AppException.class, () ->
                service.reportRefundResult(foreign, "same-order", EVENT_ID, "SUCCEEDED", "R1", completedAt));
        assertEquals("E0013", unknown.getCode());
        verify(repository).completeRefund(foreign, EVENT_ID, "same-order", stored);
    }

    @Test
    public void routesByPersistedMallAndKeepsLockThroughDeliveryWriteback() {
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        MallAccessDao mallDao = mock(MallAccessDao.class);
        MallWebhookGateway gateway = mock(MallWebhookGateway.class);
        MallTradeNotificationPortImpl port = new MallTradeNotificationPortImpl();
        ReflectionTestUtils.setField(port, "redissonClient", redisson);
        ReflectionTestUtils.setField(port, "dao", dao);
        ReflectionTestUtils.setField(port, "mallAccessDao", mallDao);
        ReflectionTestUtils.setField(port, "gateway", gateway);
        when(redisson.getLock("notify_job_lock_key_" + EVENT_ID)).thenReturn(lock);
        when(lock.tryLock()).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(dao.findPending(EVENT_ID)).thenReturn(
                MallNotifyTask.builder().mallId("mall-b").parameterJson("{}").notifyCount(4).build(), (MallNotifyTask) null);
        when(mallDao.findRegisteredCallbackUrl("mall-b")).thenReturn("https://mall-b.example/callback");
        when(gateway.send("mall-b", EVENT_ID, "https://mall-b.example/callback", "{}")).thenReturn(true);
        when(dao.updateDelivery(EVENT_ID, 1)).thenReturn(1);

        assertTrue(port.deliver(EVENT_ID));
        assertFalse(port.deliver(EVENT_ID));
        var sequence = inOrder(lock, dao, mallDao, gateway);
        sequence.verify(lock).tryLock();
        sequence.verify(dao).findPending(EVENT_ID);
        sequence.verify(mallDao).findRegisteredCallbackUrl("mall-b");
        sequence.verify(gateway).send("mall-b", EVENT_ID, "https://mall-b.example/callback", "{}");
        sequence.verify(dao).updateDelivery(EVENT_ID, 1);
        sequence.verify(lock).unlock();
        verifyNoMoreInteractions(gateway);
    }

    private static MallTradeNotificationService service(MallTradeNotificationRepository repository) {
        MallTradeNotificationService service = new MallTradeNotificationService();
        ReflectionTestUtils.setField(service, "repository", repository);
        return service;
    }
}
