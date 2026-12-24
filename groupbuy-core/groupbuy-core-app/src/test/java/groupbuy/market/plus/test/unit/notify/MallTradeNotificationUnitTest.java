package groupbuy.market.plus.test.unit.notify;

import com.alibaba.fastjson2.JSON;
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
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        MallWebhookGateway gateway = mock(MallWebhookGateway.class);
        MallTradeNotificationPortImpl port = new MallTradeNotificationPortImpl();
        ReflectionTestUtils.setField(port, "redissonClient", redisson);
        ReflectionTestUtils.setField(port, "dao", dao);
        ReflectionTestUtils.setField(port, "gateway", gateway);
        when(redisson.getLock("notify_job_lock_key_" + EVENT_ID)).thenReturn(lock);
        when(lock.tryLock()).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        when(dao.findPending(EVENT_ID)).thenReturn(
                MallNotifyTask.builder().mallId("mall-b").notifyType("HTTP").notifyUrl("https://mall-b.example/callback")
                        .parameterJson("{}").notifyCount(1).build(),
                MallNotifyTask.builder().mallId("mall-b").notifyType("HTTP").notifyUrl("https://mall-b.example/callback")
                        .parameterJson("{}").notifyCount(2).build());
        when(gateway.send("mall-b", EVENT_ID, "https://mall-b.example/callback", "{}")).thenReturn(false, true);
        when(dao.updateDelivery(EVENT_ID, 1)).thenReturn(1);

        assertFalse(port.deliver(EVENT_ID));
        assertTrue(port.deliver(EVENT_ID));
        var sequence = inOrder(lock, dao, gateway);
        sequence.verify(lock).tryLock();
        sequence.verify(dao).findPending(EVENT_ID);
        sequence.verify(gateway).send("mall-b", EVENT_ID, "https://mall-b.example/callback", "{}");
        sequence.verify(dao).updateDelivery(EVENT_ID, 2);
        sequence.verify(lock).unlock();
        sequence.verify(lock).tryLock();
        sequence.verify(dao).findPending(EVENT_ID);
        sequence.verify(gateway).send("mall-b", EVENT_ID, "https://mall-b.example/callback", "{}");
        sequence.verify(dao).updateDelivery(EVENT_ID, 1);
        sequence.verify(lock).unlock();
        verifyNoMoreInteractions(gateway);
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
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        MallWebhookGateway gateway = mock(MallWebhookGateway.class);
        EventPublisher publisher = mock(EventPublisher.class);
        MallTradeNotificationPortImpl port = new MallTradeNotificationPortImpl();
        ReflectionTestUtils.setField(port, "redissonClient", redisson);
        ReflectionTestUtils.setField(port, "dao", dao);
        ReflectionTestUtils.setField(port, "gateway", gateway);
        ReflectionTestUtils.setField(port, "eventPublisher", publisher);
        when(redisson.getLock("notify_job_lock_key_" + eventId)).thenReturn(lock);
        when(lock.tryLock()).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
        MallNotifyTask task = MallNotifyTask.builder().mallId("mall-a").notifyType("MQ")
                .notifyExchange("mall-a.events").notifyMQ("team.result").parameterJson("{}").notifyCount(1).build();
        when(dao.findPending(eventId)).thenReturn(task);
        when(publisher.publish(eventId, "mall-a.events", "team.result", "{}"))
                .thenThrow(new AmqpException("temporary send failure")).thenReturn(true);
        when(dao.updateDelivery(eventId, 1)).thenReturn(1);

        assertFalse(port.deliver(eventId));
        assertTrue(port.deliver(eventId));

        var sequence = inOrder(lock, dao, publisher);
        sequence.verify(lock).tryLock();
        sequence.verify(dao).findPending(eventId);
        sequence.verify(publisher).publish(eventId, "mall-a.events", "team.result", "{}");
        sequence.verify(dao).updateDelivery(eventId, 2);
        sequence.verify(lock).unlock();
        sequence.verify(lock).tryLock();
        sequence.verify(dao).findPending(eventId);
        sequence.verify(publisher).publish(eventId, "mall-a.events", "team.result", "{}");
        sequence.verify(dao).updateDelivery(eventId, 1);
        sequence.verify(lock).unlock();
        verifyNoInteractions(gateway);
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
