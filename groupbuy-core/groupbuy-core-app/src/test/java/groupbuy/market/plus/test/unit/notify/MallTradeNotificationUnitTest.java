package groupbuy.market.plus.test.unit.notify;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONWriter;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.MallTradeNotificationRepository;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallTradeEventVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.infrastructure.adapter.port.MallTradeNotificationPortImpl;
import groupbuy.market.plus.infrastructure.adapter.repository.MallTradeNotificationRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.po.MallNotifyTask;
import groupbuy.market.plus.infrastructure.event.EventPublisher;
import groupbuy.market.plus.infrastructure.gateway.MallWebhookGateway;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.amqp.AmqpException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.*;

public class MallTradeNotificationUnitTest {
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "merchant-a");
    private static final String EVENT_ID = "MALL_REFUND:ORDER1";
    private static final String CALLBACK_URL = "https://mall-b.example/callback";

    @Test
    public void teamResultEventsUseStableIdAndPersistCallbackSeparately() {
        MallTradeNotificationRepository repository = mock(MallTradeNotificationRepository.class);
        MallTradeNotificationService service = service(repository);
        NotifyConfigVO callback = httpCallback("https://mall-a.example/callback");
        List<String> orders = List.of("order1", "order2");
        service.enqueueTeamCompleted(OWNER, 1L, "TEAM1", orders, callback);
        service.enqueueTeamTimeout(OWNER, 1L, "TEAM1", orders, callback);

        ArgumentCaptor<MallTradeEventVO> events = ArgumentCaptor.forClass(MallTradeEventVO.class);
        verify(repository, times(2)).enqueue(events.capture(), eq(callback));
        assertEquals("MALL_TEAM:TEAM1", events.getAllValues().get(0).eventId());
        MallTradeEventVO timeout = events.getAllValues().get(1);
        assertEquals("MALL_TEAM:TEAM1", timeout.eventId());
        assertEquals("mall-a", timeout.mallId());
        assertEquals("merchant-a", timeout.merchantId());
        assertEquals(orders, timeout.outTradeNos());
        assertEquals("TEAM_TIMEOUT", timeout.type().name());
        assertFalse(JSON.parseObject(JSON.toJSONString(timeout, JSONWriter.Feature.WriteNulls))
                .containsKey("refundAmount"));
    }

    @Test
    public void resolvesRoutingTemplatePerMallAndEventBeforePersistingTasks() {
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        MallTradeNotificationRepositoryImpl repository = new MallTradeNotificationRepositoryImpl();
        ReflectionTestUtils.setField(repository, "dao", dao);
        when(dao.enqueue(any())).thenReturn(1);
        MallTradeNotificationService service = service(repository);

        NotifyConfigVO mallA = NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.MQ)
                .notifyExchange("groupbuy.internal.mall.trade").notifyMQ("mall.mall-a.#").build();
        NotifyConfigVO mallB = NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.MQ)
                .notifyExchange("groupbuy.internal.mall.trade").notifyMQ("mall.mall-b.#").build();
        service.enqueueTeamCompleted(OWNER, 1L, "TEAM1", List.of("order1"), mallA);
        service.enqueueTeamTimeout(OWNER, 1L, "TEAM2", List.of("order2"), mallA);
        service.enqueueOrderClose(OWNER, 1L, "TEAM1", "ORDER1", "order1", mallA);
        var ownerB = ActivityOwnerVO.merchant("mall-b", "merchant-b");
        service.enqueueTeamCompleted(ownerB, 1L, "TEAM3", List.of("order3"), mallB);
        assertThrows(IllegalStateException.class,
                () -> service.enqueueTeamCompleted(ownerB, 1L, "TEAM4", List.of("order4"), mallA));

        ArgumentCaptor<MallNotifyTask> tasks = ArgumentCaptor.forClass(MallNotifyTask.class);
        verify(dao, times(4)).enqueue(tasks.capture());
        assertTrue(tasks.getAllValues().stream()
                .allMatch(task -> "groupbuy.internal.mall.trade".equals(task.getNotifyExchange())));
        assertEquals(List.of("mall.mall-a.team.completed", "mall.mall-a.team.timeout",
                        "mall.mall-a.order.close-required", "mall.mall-b.team.completed"),
                tasks.getAllValues().stream().map(MallNotifyTask::getNotifyMQ).toList());
    }

    @Test
    public void virtualTeamWebhookKeepsItsExistingEventTypeAndListsOnlyFulfillmentOrders() {
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        MallTradeNotificationRepositoryImpl repository = new MallTradeNotificationRepositoryImpl();
        ReflectionTestUtils.setField(repository, "dao", dao);
        when(dao.enqueue(any())).thenReturn(1);
        MallTradeNotificationService service = service(repository);

        service.enqueueVirtuallyCompletedTeam(OWNER, 1L, "TEAM1", List.of("10001", "10002"), 3,
                httpCallback("https://mall-a.example/team-result"));

        ArgumentCaptor<MallNotifyTask> task = ArgumentCaptor.forClass(MallNotifyTask.class);
        verify(dao).enqueue(task.capture());
        var payload = JSON.parseObject(task.getValue().getParameterJson());
        assertEquals("MALL_TEAM:TEAM1", payload.getString("eventId"));
        assertEquals("TEAM_COMPLETED", payload.getString("type"));
        assertEquals("VIRTUAL", payload.getString("completionMode"));
        assertEquals(2, payload.getIntValue("realPaidCount"));
        assertEquals(3, payload.getIntValue("virtualFilledCount"));
        assertEquals(List.of("10001", "10002"), payload.getJSONArray("outTradeNos").toJavaList(String.class));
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
    public void persistsSnapshotAddressOutsideTheCallbackMessage() {
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        MallTradeNotificationRepositoryImpl repository = new MallTradeNotificationRepositoryImpl();
        ReflectionTestUtils.setField(repository, "dao", dao);
        when(dao.enqueue(any())).thenReturn(1);
        MallTradeNotificationService service = service(repository);

        service.enqueueTeamTimeout(OWNER, 1L, "TEAM1", List.of("10001"),
                httpCallback("https://mall-a.example/team-result"));

        ArgumentCaptor<MallNotifyTask> task = ArgumentCaptor.forClass(MallNotifyTask.class);
        verify(dao).enqueue(task.capture());
        assertEquals("https://mall-a.example/team-result", task.getValue().getNotifyUrl());
        assertEquals(Integer.valueOf(9), task.getValue().getTaskType());
        assertEquals("TEAM_TIMEOUT", JSON.parseObject(task.getValue().getParameterJson()).getString("type"));
        assertFalse(task.getValue().getParameterJson().contains("https://mall-a.example/team-result"));
    }

    @Test
    public void routesByPersistedMallAndKeepsLockThroughDeliveryWriteback() {
        DeliveryFixture delivery = new DeliveryFixture(EVENT_ID);
        RLock firstSlot = delivery.httpSlot(0, false);
        RLock secondSlot = delivery.httpSlot(1, true);
        when(delivery.dao.findPending(EVENT_ID)).thenReturn(httpTask(1), httpTask(2));
        when(delivery.dao.startDelivery(EVENT_ID, 1, 120)).thenReturn(1);
        when(delivery.dao.startDelivery(EVENT_ID, 2, 300)).thenReturn(1);
        when(delivery.gateway.send(eq("mall-b"), eq(EVENT_ID), eq(CALLBACK_URL), eq("{}"), anyInt())).thenReturn(false, true);
        when(delivery.dao.updateDelivery(EVENT_ID, 2, 2, 120)).thenReturn(1);
        when(delivery.dao.updateDelivery(EVENT_ID, 3, 1, null)).thenReturn(1);

        assertFalse(delivery.port.deliver(EVENT_ID));
        assertTrue(delivery.port.deliver(EVENT_ID));
        var sequence = inOrder(delivery.eventLock, delivery.dao, firstSlot, secondSlot, delivery.gateway);
        sequence.verify(delivery.eventLock).tryLock();
        sequence.verify(delivery.dao).findPending(EVENT_ID);
        sequence.verify(firstSlot).tryLock();
        sequence.verify(secondSlot).tryLock();
        sequence.verify(delivery.dao).startDelivery(EVENT_ID, 1, 120);
        sequence.verify(delivery.gateway).send("mall-b", EVENT_ID, CALLBACK_URL, "{}", 2);
        sequence.verify(delivery.dao).updateDelivery(EVENT_ID, 2, 2, 120);
        sequence.verify(secondSlot).unlock();
        sequence.verify(delivery.eventLock).unlock();
        sequence.verify(delivery.eventLock).tryLock();
        sequence.verify(delivery.dao).findPending(EVENT_ID);
        sequence.verify(firstSlot).tryLock();
        sequence.verify(secondSlot).tryLock();
        sequence.verify(delivery.dao).startDelivery(EVENT_ID, 2, 300);
        sequence.verify(delivery.gateway).send("mall-b", EVENT_ID, CALLBACK_URL, "{}", 3);
        sequence.verify(delivery.dao).updateDelivery(EVENT_ID, 3, 1, null);
        sequence.verify(secondSlot).unlock();
        sequence.verify(delivery.eventLock).unlock();
        verify(firstSlot, never()).unlock();
        verifyNoMoreInteractions(delivery.gateway);
    }

    @Test
    public void skipsHttpDeliveryWithoutConsumingAnAttemptWhenBothMallSlotsAreBusy() {
        DeliveryFixture delivery = new DeliveryFixture(EVENT_ID);
        RLock firstSlot = delivery.httpSlot(0, false);
        RLock secondSlot = delivery.httpSlot(1, false);
        when(delivery.dao.findPending(EVENT_ID)).thenReturn(httpTask(1));

        assertFalse(delivery.port.deliver(EVENT_ID));

        verify(firstSlot).tryLock();
        verify(secondSlot).tryLock();
        verify(firstSlot, never()).unlock();
        verify(secondSlot, never()).unlock();
        verify(delivery.eventLock).unlock();
        verify(delivery.dao).findPending(EVENT_ID);
        verifyNoMoreInteractions(delivery.dao);
        verifyNoInteractions(delivery.gateway);
    }

    @Test
    public void skipsDeliveryWhenTheEventIsNoLongerDueAfterTakingItsLock() {
        DeliveryFixture delivery = new DeliveryFixture(EVENT_ID);

        assertFalse(delivery.port.deliver(EVENT_ID));

        var sequence = inOrder(delivery.eventLock, delivery.dao);
        sequence.verify(delivery.eventLock).tryLock();
        sequence.verify(delivery.dao).findPending(EVENT_ID);
        sequence.verify(delivery.eventLock).unlock();
        verify(delivery.redisson).getLock("notify_job_lock_key_" + EVENT_ID);
        verifyNoMoreInteractions(delivery.redisson, delivery.dao);
        verifyNoInteractions(delivery.gateway, delivery.publisher);
    }

    @Test
    public void skipsSendingWhenTheAttemptReservationNoLongerMatches() {
        DeliveryFixture delivery = new DeliveryFixture(EVENT_ID);
        RLock slot = delivery.httpSlot(0, true);
        when(delivery.dao.findPending(EVENT_ID)).thenReturn(httpTask(0));

        assertFalse(delivery.port.deliver(EVENT_ID));

        var sequence = inOrder(slot, delivery.eventLock, delivery.dao);
        sequence.verify(slot).tryLock();
        sequence.verify(delivery.dao).startDelivery(EVENT_ID, 0, 30);
        sequence.verify(slot).unlock();
        sequence.verify(delivery.eventLock).unlock();
        verify(delivery.dao).findPending(EVENT_ID);
        verifyNoMoreInteractions(delivery.dao);
        verifyNoInteractions(delivery.gateway, delivery.publisher);
    }

    @Test
    public void recordsFourRetryDelaysBeforeMarkingTheFifthFailureTerminal() {
        DeliveryFixture delivery = new DeliveryFixture(EVENT_ID);
        delivery.httpSlot(0, true);
        when(delivery.dao.findPending(EVENT_ID)).thenReturn(httpTask(0), httpTask(1), httpTask(2), httpTask(3), httpTask(4));
        when(delivery.dao.startDelivery(eq(EVENT_ID), anyInt(), anyInt())).thenReturn(1);
        when(delivery.dao.updateDelivery(eq(EVENT_ID), anyInt(), anyInt(), nullable(Integer.class))).thenReturn(1);

        for (int attempt = 0; attempt < 5; attempt++) {
            assertFalse(delivery.port.deliver(EVENT_ID));
        }

        var updates = inOrder(delivery.dao);
        updates.verify(delivery.dao).startDelivery(EVENT_ID, 0, 30);
        updates.verify(delivery.dao).updateDelivery(EVENT_ID, 1, 2, 30);
        updates.verify(delivery.dao).startDelivery(EVENT_ID, 1, 120);
        updates.verify(delivery.dao).updateDelivery(EVENT_ID, 2, 2, 120);
        updates.verify(delivery.dao).startDelivery(EVENT_ID, 2, 300);
        updates.verify(delivery.dao).updateDelivery(EVENT_ID, 3, 2, 300);
        updates.verify(delivery.dao).startDelivery(EVENT_ID, 3, 900);
        updates.verify(delivery.dao).updateDelivery(EVENT_ID, 4, 2, 900);
        updates.verify(delivery.dao).startDelivery(EVENT_ID, 4, 30);
        updates.verify(delivery.dao).updateDelivery(EVENT_ID, 5, 3, null);
        verify(delivery.gateway, times(5)).send(eq("mall-b"), eq(EVENT_ID), eq(CALLBACK_URL), eq("{}"), anyInt());
    }

    @Test
    public void marksTheUncertainFifthAttemptFailedWithoutSendingAgainAfterAWritebackFailure() {
        DeliveryFixture delivery = new DeliveryFixture(EVENT_ID);
        RLock slot = delivery.httpSlot(0, true);
        when(delivery.dao.findPending(EVENT_ID)).thenReturn(httpTask(4), httpTask(5));
        when(delivery.dao.startDelivery(EVENT_ID, 4, 30)).thenReturn(1);
        when(delivery.gateway.send("mall-b", EVENT_ID, CALLBACK_URL, "{}", 5)).thenReturn(true);
        when(delivery.dao.updateDelivery(EVENT_ID, 5, 1, null)).thenThrow(new IllegalStateException("write failed"));
        when(delivery.dao.updateDelivery(EVENT_ID, 5, 3, null)).thenReturn(1);

        assertThrows(IllegalStateException.class, () -> delivery.port.deliver(EVENT_ID));
        assertFalse(delivery.port.deliver(EVENT_ID));

        var sequence = inOrder(delivery.dao, delivery.gateway, slot, delivery.eventLock);
        sequence.verify(delivery.dao).startDelivery(EVENT_ID, 4, 30);
        sequence.verify(delivery.gateway).send("mall-b", EVENT_ID, CALLBACK_URL, "{}", 5);
        sequence.verify(delivery.dao).updateDelivery(EVENT_ID, 5, 1, null);
        sequence.verify(slot).unlock();
        sequence.verify(delivery.eventLock).unlock();
        sequence.verify(delivery.eventLock).tryLock();
        sequence.verify(delivery.dao).findPending(EVENT_ID);
        sequence.verify(delivery.dao).updateDelivery(EVENT_ID, 5, 3, null);
        sequence.verify(delivery.eventLock).unlock();
        verify(slot).tryLock();
        verifyNoMoreInteractions(delivery.gateway);
    }

    @Test
    public void skipsInterruptedWorkerBeforeAcquiringTheEventLock() {
        DeliveryFixture delivery = new DeliveryFixture(EVENT_ID);

        Thread.currentThread().interrupt();
        try {
            assertFalse(delivery.port.deliver(EVENT_ID));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }

        verifyNoInteractions(delivery.redisson, delivery.dao, delivery.gateway, delivery.publisher);
    }

    @Test
    public void restoresTheMqWorkerInterruptAfterRecordingTheAttemptAndReleasingTheEventLock() throws Exception {
        String eventId = "MALL_TEAM:TEAM1";
        DeliveryFixture delivery = new DeliveryFixture(eventId);
        when(delivery.dao.findPending(eventId)).thenReturn(MallNotifyTask.builder().mallId("mall-a").notifyType("MQ")
                .notifyExchange("mall-a.events").notifyMQ("team.result").parameterJson("{}").notifyCount(0).build());
        when(delivery.dao.startDelivery(eventId, 0, 30)).thenReturn(1);
        when(delivery.publisher.publish(eventId, "mall-a.events", "team.result", "{}"))
                .thenThrow(new InterruptedException());
        when(delivery.dao.updateDelivery(eventId, 1, 2, 30)).thenAnswer(invocation -> {
            assertFalse(Thread.currentThread().isInterrupted());
            return 1;
        });
        doAnswer(invocation -> {
            assertFalse(Thread.currentThread().isInterrupted());
            return null;
        }).when(delivery.eventLock).unlock();

        try {
            assertFalse(delivery.port.deliver(eventId));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }

        verify(delivery.dao).updateDelivery(eventId, 1, 2, 30);
        verify(delivery.eventLock).unlock();
    }

    @Test
    public void persistsMqDestinationOutsideThePayloadAndRejectsConflictingDuplicate() {
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        MallTradeNotificationRepositoryImpl repository = new MallTradeNotificationRepositoryImpl();
        ReflectionTestUtils.setField(repository, "dao", dao);
        when(dao.enqueue(any())).thenReturn(1).thenThrow(new DuplicateKeyException("duplicate"));
        MallTradeNotificationService service = service(repository);
        NotifyConfigVO mq = NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.MQ)
                .notifyExchange("mall-a.events").notifyMQ("team.result").build();

        service.enqueueTeamCompleted(OWNER, 1L, "TEAM1", List.of("10001"), mq);

        ArgumentCaptor<MallNotifyTask> inserted = ArgumentCaptor.forClass(MallNotifyTask.class);
        verify(dao).enqueue(inserted.capture());
        MallNotifyTask task = inserted.getValue();
        assertEquals("MQ", task.getNotifyType());
        assertEquals("mall-a.events", task.getNotifyExchange());
        assertEquals("team.result", task.getNotifyMQ());
        assertNull(task.getNotifyUrl());
        assertFalse(task.getParameterJson().contains("mall-a.events"));
        assertFalse(task.getParameterJson().contains("team.result"));

        when(dao.findForUpdate("MALL_TEAM:TEAM1")).thenReturn(task);
        service.enqueueTeamCompleted(OWNER, 1L, "TEAM1", List.of("10001"), mq);

        mq.setNotifyMQ("team.result.changed");
        assertThrows(DuplicateKeyException.class, () ->
                service.enqueueTeamCompleted(OWNER, 1L, "TEAM1", List.of("10001"), mq));
    }

    @Test
    public void retriesMqSendFailureAndUsesTheSamePersistedDestination() throws Exception {
        String eventId = "MALL_TEAM:TEAM1";
        DeliveryFixture delivery = new DeliveryFixture(eventId);
        MallNotifyTask task = MallNotifyTask.builder().mallId("mall-a").notifyType("MQ")
                .notifyExchange("mall-a.events").notifyMQ("team.result").parameterJson("{}").notifyCount(0).build();
        when(delivery.dao.findPending(eventId)).thenReturn(task);
        when(delivery.dao.startDelivery(eventId, 0, 30)).thenReturn(1);
        when(delivery.dao.startDelivery(eventId, 1, 120)).thenReturn(1);
        when(delivery.publisher.publish(eventId, "mall-a.events", "team.result", "{}"))
                .thenThrow(new AmqpException("temporary send failure")).thenReturn(true);
        when(delivery.dao.updateDelivery(eventId, 1, 2, 30)).thenReturn(1);
        when(delivery.dao.updateDelivery(eventId, 2, 1, null)).thenReturn(1);

        assertFalse(delivery.port.deliver(eventId));
        task.setNotifyCount(1);
        assertTrue(delivery.port.deliver(eventId));

        var sequence = inOrder(delivery.eventLock, delivery.dao, delivery.publisher);
        sequence.verify(delivery.eventLock).tryLock();
        sequence.verify(delivery.dao).findPending(eventId);
        sequence.verify(delivery.dao).startDelivery(eventId, 0, 30);
        sequence.verify(delivery.publisher).publish(eventId, "mall-a.events", "team.result", "{}");
        sequence.verify(delivery.dao).updateDelivery(eventId, 1, 2, 30);
        sequence.verify(delivery.eventLock).unlock();
        sequence.verify(delivery.eventLock).tryLock();
        sequence.verify(delivery.dao).findPending(eventId);
        sequence.verify(delivery.dao).startDelivery(eventId, 1, 120);
        sequence.verify(delivery.publisher).publish(eventId, "mall-a.events", "team.result", "{}");
        sequence.verify(delivery.dao).updateDelivery(eventId, 2, 1, null);
        sequence.verify(delivery.eventLock).unlock();
        verify(delivery.redisson, times(2)).getLock("notify_job_lock_key_" + eventId);
        verifyNoMoreInteractions(delivery.redisson);
        verifyNoInteractions(delivery.gateway);
    }

    private static MallNotifyTask httpTask(int notifyCount) {
        return MallNotifyTask.builder().mallId("mall-b").notifyType("HTTP").notifyUrl(CALLBACK_URL)
                .parameterJson("{}").notifyCount(notifyCount).build();
    }

    private static final class DeliveryFixture {
        private final RedissonClient redisson = mock(RedissonClient.class);
        private final RLock eventLock = mock(RLock.class);
        private final MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        private final MallWebhookGateway gateway = mock(MallWebhookGateway.class);
        private final EventPublisher publisher = mock(EventPublisher.class);
        private final MallTradeNotificationPortImpl port = new MallTradeNotificationPortImpl();

        private DeliveryFixture(String eventId) {
            ReflectionTestUtils.setField(port, "redissonClient", redisson);
            ReflectionTestUtils.setField(port, "dao", dao);
            ReflectionTestUtils.setField(port, "gateway", gateway);
            ReflectionTestUtils.setField(port, "eventPublisher", publisher);
            when(redisson.getLock("notify_job_lock_key_" + eventId)).thenReturn(eventLock);
            when(eventLock.tryLock()).thenReturn(true);
            when(eventLock.isHeldByCurrentThread()).thenReturn(true);
        }

        private RLock httpSlot(int slot, boolean available) {
            RLock lock = mock(RLock.class);
            when(redisson.getLock("mall_notify_http_slot:mall-b:" + slot)).thenReturn(lock);
            when(lock.tryLock()).thenReturn(available);
            when(lock.isHeldByCurrentThread()).thenReturn(available);
            return lock;
        }
    }

    private static NotifyConfigVO httpCallback(String url) {
        return NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.HTTP).notifyUrl(url).build();
    }

    private static MallTradeNotificationService service(MallTradeNotificationRepository repository) {
        MallTradeNotificationService service = new MallTradeNotificationService();
        ReflectionTestUtils.setField(service, "repository", repository);
        return service;
    }
}
