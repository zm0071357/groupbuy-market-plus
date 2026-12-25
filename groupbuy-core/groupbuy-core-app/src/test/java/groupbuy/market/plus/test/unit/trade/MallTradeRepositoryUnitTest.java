package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.aggregate.LockOrderAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.RefundOrderAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.SettleOrderAggregate;
import groupbuy.market.plus.domain.trade.model.entity.CheckLockResEntity;
import groupbuy.market.plus.domain.trade.model.entity.GroupBuyTeamEntity;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderDetailEntity;
import groupbuy.market.plus.domain.trade.model.entity.UserEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderPaySuccessEntity;
import groupbuy.market.plus.domain.trade.model.entity.RefundOrderEntity;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.model.valobj.TimedOutMallTeamVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.infrastructure.adapter.repository.TradeRepositoryImpl;
import groupbuy.market.plus.infrastructure.id.SnowflakeTeamIdGenerator;
import groupbuy.market.plus.infrastructure.adapter.repository.SkipGroupLedger;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.InviteDao;
import groupbuy.market.plus.infrastructure.dao.MallAccessDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamOrderDao;
import groupbuy.market.plus.infrastructure.dao.NotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeam;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeamOrder;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 商城订单结算、退单与组队结果通知的事务行为。 */
public class MallTradeRepositoryUnitTest {
    @Test
    public void settledOrdersCanStillBeRefunded() {
        assertEquals("SETTLED", OrderStatusEnum.valueOf(4).name());
        assertTrue(groupbuy.market.plus.domain.trade.model.valobj.RefundTypeEnum.TEAM_COMPLETE_PAID_REFUND.matches(
                OrderStatusEnum.valueOf(4), groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum.COMPLETE));
    }
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "seller-a");
    private static final String TEAM = "TEAM00000001";
    private static final String ORDER = "ORDER000000000001";
    private static final String OUT_TRADE_NO = "10001";
    private static final String CALLBACK_URL = "https://mall-a.example/callback";
    private static final Date CREATED_AT = new Date(1000);
    private static final Date PAID_AT = new Date(2000);
    private static final Date DEADLINE = new Date(System.currentTimeMillis() + 60_000);
    private static final BigDecimal LOCKED_AMOUNT = new BigDecimal("52.00");

    private final GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
    private final InviteDao invites = mock(InviteDao.class);
    private final GroupBuyTeamOrderDao orders = mock(GroupBuyTeamOrderDao.class);
    private final NotifyTaskDao internalNotifications = mock(NotifyTaskDao.class);
    private final MallTradeNotificationService notifications = mock(MallTradeNotificationService.class);
    private final SkipGroupLedger skipGroupLedger = mock(SkipGroupLedger.class);
    private final TradeRepositoryImpl repository = new TradeRepositoryImpl();

    @Before
    public void prepare() {
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", teams);
        ReflectionTestUtils.setField(repository, "teamIdGenerator", new SnowflakeTeamIdGenerator(0, Clock.systemUTC()));
        ReflectionTestUtils.setField(repository, "inviteDao", invites);
        ReflectionTestUtils.setField(repository, "groupBuyTeamOrderDao", orders);
        ReflectionTestUtils.setField(repository, "notifyTaskDao", internalNotifications);
        ReflectionTestUtils.setField(repository, "mallTradeNotificationService", notifications);
        ReflectionTestUtils.setField(repository, "skipGroupLedger", skipGroupLedger);
        when(teams.getScopedTeamForUpdate(any())).thenReturn(GroupBuyTeam.builder()
                .teamId(TEAM).activityId(1L).status(0).targetCount(1).endTime(DEADLINE).notifyUrl(CALLBACK_URL).build());
    }

    @Test
    public void openingPersistsQualificationRuleAndMallMqTarget() {
        MallAccessDao malls = mock(MallAccessDao.class);
        ReflectionTestUtils.setField(repository, "mallAccessDao", malls);
        when(malls.lockEnabledMall(OWNER.getMallId())).thenReturn(1);
        var checked = new CustomerRuleVO(14, 0);
        repository.lockOrder(LockOrderAggregate.builder()
                .userEntity(UserEntity.builder().userId("returning-customer").build())
                .groupBuyTeamEntity(GroupBuyTeamEntity.builder().owner(OWNER).activityId(1L)
                        .goodsId("item").targetCount(2).validTime(15).eligibilityShopId("seller-a")
                        .notifyConfigVO(mqTarget()).build())
                .orderDetailEntity(OrderDetailEntity.builder().originalPrice(LOCKED_AMOUNT).payPrice(LOCKED_AMOUNT)
                        .goodsId("item").outTradeNo(OUT_TRADE_NO).build())
                .checkLockResEntity(CheckLockResEntity.builder().isHeader(true).openingCustomerRule(checked).build())
                .build());

        verify(teams).insert(argThat(team -> team.getTeamId().matches("TEAM[0-9]{16,19}")
                && Integer.valueOf(14).equals(team.getCustomerNewDays())
                && Integer.valueOf(0).equals(team.getCustomerMaxCompletedOrders()) && OWNER.getMallId().equals(team.getMallId())
                && "MQ".equals(team.getNotifyType()) && "mall.trade".equals(team.getNotifyExchange())
                && "mall-a.result".equals(team.getNotifyMQ()) && team.getNotifyUrl() == null));
    }

    @Test
    public void readsTeamSnapshotAndUsesHistoricalDefaultsWithoutConfigurationLookup() {
        var historical = GroupBuyTeam.builder().eligibilityShopId("seller-a").status(0).notifyType("HTTP").build();
        var scoped = GroupBuyTeam.builder().eligibilityShopId("seller-a").customerNewDays(14)
                .customerMaxCompletedOrders(0).status(0).notifyType("HTTP").build();
        when(teams.getScopedTeam(any())).thenReturn(historical, scoped);

        assertEquals(CustomerRuleVO.DEFAULT, repository.getTeamById(OWNER, TEAM).getCustomerRule());
        assertEquals(new CustomerRuleVO(14, 0), repository.getTeamById(OWNER, TEAM).getCustomerRule());
    }

    @Test
    public void scopedLookupDoesNotUseCaseInsensitiveMatchFromLegacyColumn() {
        GroupBuyTeamOrder existing = persisted(OrderStatusEnum.CREATE, null);
        existing.setOutTradeNo("Order-A");
        when(orders.findMallOrder(any())).thenReturn(existing);
        assertNull(repository.findMallOrder(OWNER, "order-a"));
        assertEquals("Order-A", repository.findMallOrder(OWNER, "Order-A").getOutTradeNo());
    }

    @Test
    public void replayRejectsAStoredOrderFromAnotherShopBeforeMappingItsData() {
        var taken = GroupBuyTeamOrder.builder().merchantId("other-shop").outTradeNo(OUT_TRADE_NO).build();
        when(orders.findMallOrderForReplay(OWNER.getMallId(), OUT_TRADE_NO)).thenReturn(taken);

        assertEquals("E0051", assertThrows(AppException.class,
                () -> repository.findMallOrderForReplay(OWNER, OUT_TRADE_NO)).getCode());
    }

    @Test
    public void replayRejectsAnInexactOrderNumberMatchedByALegacyCollation() {
        var taken = GroupBuyTeamOrder.builder().merchantId(OWNER.getMerchantId()).outTradeNo("Order-A").build();
        when(orders.findMallOrderForReplay(OWNER.getMallId(), "order-a")).thenReturn(taken);

        assertEquals("E0051", assertThrows(AppException.class,
                () -> repository.findMallOrderForReplay(OWNER, "order-a")).getCode());
    }

    @Test
    public void replayUsesTheShortenedSalesDeadlineAfterOffline() {
        GroupBuyTeamOrder order = persisted(OrderStatusEnum.CREATE, null);
        order.setEndTime(new Date(5000));
        order.setTeamSalesEndTime(new Date(4000));
        order.setMerchantId(OWNER.getMerchantId());
        when(orders.findMallOrder(any())).thenReturn(order);
        when(orders.findMallOrderForReplay(OWNER.getMallId(), OUT_TRADE_NO)).thenReturn(order);

        assertEquals(new Date(4000), repository.findMallOrder(OWNER, OUT_TRADE_NO).getEndTime());
        var replay = repository.findMallOrderForReplay(OWNER, OUT_TRADE_NO);
        assertEquals(new Date(4000), replay.getEndTime());
        assertEquals(TEAM, replay.getTeamId());
    }

    @Test
    public void finalScopedPaymentLocksTeamBeforeOrderAndWritesOneMallEvent() {
        GroupBuyTeamOrder awaiting = persisted(OrderStatusEnum.CREATE, null);
        GroupBuyTeamOrder paid = persisted(OrderStatusEnum.COMPLETE, PAID_AT);
        when(orders.getScopedOrderForUpdate(any())).thenReturn(awaiting, paid);
        when(orders.updateScopedOrderStatusComplete(any())).thenReturn(1);
        when(teams.incrementScopedCompleteCount(any())).thenReturn(1);
        when(teams.completeScopedTeam(any())).thenReturn(1);
        when(orders.getScopedCompleteTeamOrders(any())).thenReturn(List.of(paid));
        when(orders.settlePaidTeamOrders(any())).thenReturn(1);
        SettleOrderAggregate first = confirmation();

        assertNotNull(repository.settleOrder(first));
        assertNull(repository.settleOrder(first));

        var sequence = inOrder(teams, orders, notifications);
        sequence.verify(teams).getScopedTeamForUpdate(argThat(team ->
                TEAM.equals(team.getTeamId()) && "mall-a".equals(team.getMallId()) && "seller-a".equals(team.getMerchantId())));
        sequence.verify(orders).getScopedOrderForUpdate(argThat(order ->
                ORDER.equals(order.getOrderId()) && TEAM.equals(order.getTeamId()) && "mall-a".equals(order.getMallId())));
        sequence.verify(orders).updateScopedOrderStatusComplete(any());
        sequence.verify(teams).incrementScopedCompleteCount(any());
        sequence.verify(notifications).enqueueTeamCompleted(OWNER, 1L, TEAM, List.of(OUT_TRADE_NO), httpTarget());
        verify(orders, times(1)).updateScopedOrderStatusComplete(any());
        verify(skipGroupLedger).earn(List.of(paid));
    }

    @Test
    public void finalScopedPaymentUsesMqDestinationSavedOnTheTeam() {
        GroupBuyTeam team = GroupBuyTeam.builder().teamId(TEAM).activityId(1L).status(0).targetCount(1).endTime(DEADLINE)
                .notifyType("MQ").notifyExchange("mall.trade").notifyMQ("mall-a.result").build();
        GroupBuyTeamOrder paid = persisted(OrderStatusEnum.COMPLETE, PAID_AT);
        when(teams.getScopedTeamForUpdate(any())).thenReturn(team);
        when(orders.getScopedOrderForUpdate(any())).thenReturn(persisted(OrderStatusEnum.CREATE, null));
        when(orders.updateScopedOrderStatusComplete(any())).thenReturn(1);
        when(teams.incrementScopedCompleteCount(any())).thenReturn(1);
        when(teams.completeScopedTeam(any())).thenReturn(1);
        when(orders.getScopedCompleteTeamOrders(any())).thenReturn(List.of(paid));
        when(orders.settlePaidTeamOrders(any())).thenReturn(1);

        assertNotNull(repository.settleOrder(confirmation()));

        verify(notifications).enqueueTeamCompleted(OWNER, 1L, TEAM, List.of(OUT_TRADE_NO), mqTarget());
    }

    @Test
    public void virtualCompletionCreditsOnlyPaidOrdersAndKeepsExistingTeamScope() {
        GroupBuyTeam team = GroupBuyTeam.builder().teamId(TEAM).activityId(1L).status(0)
                .targetCount(5).minimumRealPaidCount(2).completeCount(2).lockCount(3).endTime(new Date(3000))
                .paymentReportDeadline(new Date(4000)).notifyType("MQ").notifyExchange("mall.trade").notifyMQ("mall-a.result").build();
        GroupBuyTeamOrder first = persisted(OrderStatusEnum.COMPLETE, PAID_AT);
        GroupBuyTeamOrder second = persisted(OrderStatusEnum.COMPLETE, PAID_AT);
        second.setOrderId("ORDER000000000002");
        second.setOutTradeNo("10002");
        GroupBuyTeamOrder unpaid = persisted(OrderStatusEnum.CREATE, null);
        unpaid.setOrderId("ORDER000000000003");
        unpaid.setOutTradeNo("10003");
        when(teams.getScopedTeamForUpdate(any())).thenReturn(team, GroupBuyTeam.builder().status(1).build());
        when(orders.getScopedCompleteTeamOrders(any())).thenReturn(List.of(first, second));
        when(orders.settlePaidTeamOrders(any())).thenReturn(2);
        when(orders.listScopedUnpaidTeamOrders(any())).thenReturn(List.of(unpaid));
        when(orders.getScopedOrderForUpdate(any())).thenReturn(unpaid);
        when(orders.updateOrderStatusRefund(any())).thenReturn(1);
        when(teams.updateTeamByTeamInCompleteUnPaidRefund(any())).thenReturn(1);
        when(teams.completeVirtualTeam(any())).thenReturn(1);

        assertTrue(repository.completeExpiredVirtualTeam(OWNER, TEAM));
        assertFalse(repository.completeExpiredVirtualTeam(OWNER, TEAM));

        var sequence = inOrder(teams, orders, invites, skipGroupLedger, notifications);
        sequence.verify(teams, times(1)).getScopedTeamForUpdate(argThat(scoped -> TEAM.equals(scoped.getTeamId())));
        sequence.verify(orders).updateOrderStatusRefund(argThat(order ->
                "ORDER000000000003".equals(order.getOrderId()) && OrderStatusEnum.CLOSE.getCode().equals(order.getTargetStatus())));
        sequence.verify(notifications).enqueueOrderClose(OWNER, 1L, TEAM, "ORDER000000000003", "10003", mqTarget());
        sequence.verify(teams).completeVirtualTeam(argThat(scoped ->
                TEAM.equals(scoped.getTeamId()) && Integer.valueOf(2).equals(scoped.getCompleteCount())));
        sequence.verify(invites).inviteExpire(List.of(TEAM));
        sequence.verify(skipGroupLedger).earn(List.of(first, second));
        sequence.verify(notifications).enqueueVirtuallyCompletedTeam(OWNER, 1L, TEAM,
                List.of(OUT_TRADE_NO, "10002"), 3, mqTarget());
        verify(teams, never()).completeScopedTeam(any());
    }

    @Test
    public void virtualCompletionWaitsForSavedDeadlineAndRespectsPlatformBan() {
        GroupBuyTeam team = GroupBuyTeam.builder().teamId(TEAM).activityId(1L).status(0)
                .targetCount(5).minimumRealPaidCount(2).completeCount(2).endTime(new Date(3000))
                .paymentReportDeadline(DEADLINE).build();
        when(teams.getScopedTeamForUpdate(any())).thenReturn(team);

        assertFalse(repository.completeExpiredVirtualTeam(OWNER, TEAM));
        team.setPaymentReportDeadline(new Date(4000));
        team.setVirtualCompletionBlocked(true);
        assertFalse(repository.completeExpiredVirtualTeam(OWNER, TEAM));

        verifyNoInteractions(orders, skipGroupLedger, notifications);
    }

    @Test
    public void rejectsPaymentBeforeOrderCreationBeforeMutatingOrder() {
        when(orders.getScopedOrderForUpdate(any())).thenReturn(persisted(OrderStatusEnum.CREATE, null));
        SettleOrderAggregate early = confirmation();
        early.getOrderPaySuccessEntity().setOutTradeNoPayTime(new Date(CREATED_AT.getTime() - 1));

        AppException failure = assertThrows(AppException.class, () -> repository.settleOrder(early));

        assertEquals("E0016", failure.getCode());
        verify(orders, never()).updateScopedOrderStatusComplete(any());
    }

    @Test
    public void acceptsPaymentBeforeSalesDeadlineUntilTheSavedReportDeadline() {
        GroupBuyTeam team = GroupBuyTeam.builder().teamId(TEAM).status(0)
                .endTime(new Date(3000))
                .paymentReportDeadline(new Date(System.currentTimeMillis() + 60_000)).build();
        when(teams.getScopedTeamForUpdate(any())).thenReturn(team);
        when(orders.getScopedOrderForUpdate(any())).thenReturn(persisted(OrderStatusEnum.CREATE, null));
        when(orders.updateScopedOrderStatusComplete(any())).thenReturn(1);
        when(teams.incrementScopedCompleteCount(any())).thenReturn(1);

        assertNull(repository.settleOrder(confirmation()));
        verify(orders).updateScopedOrderStatusComplete(any());

        team.setPaymentReportDeadline(new Date(4000));
        assertEquals("E0016", assertThrows(AppException.class,
                () -> repository.settleOrder(confirmation())).getCode());
        verify(orders, times(1)).updateScopedOrderStatusComplete(any());
    }

    @Test
    public void rejectsPaymentPastDeadlineEvenInTheSameSecond() {
        when(orders.getScopedOrderForUpdate(any())).thenReturn(persisted(OrderStatusEnum.CREATE, null));
        SettleOrderAggregate late = confirmation();
        late.getOrderPaySuccessEntity().setOutTradeNoPayTime(new Date(DEADLINE.getTime() + 1));

        AppException failure = assertThrows(AppException.class, () -> repository.settleOrder(late));

        assertEquals("E0016", failure.getCode());
        verify(orders, never()).updateScopedOrderStatusComplete(any());
    }

    @Test
    public void latePaymentRecordsPaymentOnceWithoutReopeningTeam() {
        when(orders.getScopedOrderForUpdate(any()))
                .thenReturn(persisted(OrderStatusEnum.CLOSE, null), persisted(OrderStatusEnum.CLOSE, PAID_AT));
        when(orders.recordScopedLatePayment(any())).thenReturn(1);

        Date paidAtWithMilliseconds = new Date(PAID_AT.getTime() + 123);
        assertTrue(repository.recordLatePayment(snapshot(), paidAtWithMilliseconds));
        assertTrue(repository.recordLatePayment(snapshot(), paidAtWithMilliseconds));

        verify(orders, times(1)).recordScopedLatePayment(argThat(order -> PAID_AT.equals(order.getOutTradeNoPayTime())));
        verifyNoInteractions(notifications);
        verify(teams, never()).incrementScopedCompleteCount(any());
    }

    @Test
    public void timeoutForUnpaidOrderClosesWithinOwnershipAndKeepsInventoryEvent() {
        GroupBuyTeamOrder awaiting = persisted(OrderStatusEnum.CREATE, null);
        awaiting.setActivityId(1L);
        when(orders.getScopedOrderForUpdate(any())).thenReturn(awaiting);
        when(orders.updateOrderStatusRefund(any())).thenReturn(1);
        when(teams.updateTeamByTeamInCompleteUnPaidRefund(any())).thenReturn(1);
        RefundOrderEntity refund = RefundOrderEntity.builder().owner(OWNER).teamId(TEAM).orderId(ORDER)
                .userId("user-1").activityId(1L).outTradeNo(OUT_TRADE_NO).timeoutRefund(true).build();

        repository.teamInCompleteUnPaidRefund(RefundOrderAggregate.builder()
                .refundOrderEntity(refund).teamProgressVO(TeamProgressVO.builder().lockCount(-1).build()).build());

        verify(orders).updateOrderStatusRefund(argThat(order -> OrderStatusEnum.CREATE.getCode().equals(order.getStatus())
                && OrderStatusEnum.CLOSE.getCode().equals(order.getTargetStatus()) && "mall-a".equals(order.getMallId())
                && "seller-a".equals(order.getMerchantId()) && Boolean.TRUE.equals(order.getTimeoutRefund())));
        verifyNoInteractions(notifications);
        verify(internalNotifications).insert(argThat(task -> task.getParameterJson().contains("\"mallId\":\"mall-a\"")));
    }

    @Test
    public void timeoutCandidatesKeepTheTeamOwnerAndNotificationSnapshot() {
        GroupBuyTeam team = GroupBuyTeam.builder().mallId(OWNER.getMallId()).merchantId(OWNER.getMerchantId())
                .activityId(1L).teamId(TEAM).notifyType("MQ").notifyExchange("mall.trade").notifyMQ("mall-a.result").build();
        List<String> teamIds = List.of(TEAM);
        when(teams.listScopedTeamsReadyToFail(teamIds)).thenReturn(List.of(team));
        when(teams.updateTimeoutTeamFail(teamIds)).thenReturn(2);

        assertEquals(2, repository.failExpiredLegacyTeams(teamIds));
        assertEquals(List.of(new TimedOutMallTeamVO(OWNER, 1L, TEAM, mqTarget())),
                repository.findMallTeamsReadyToFail(teamIds));
        verifyNoInteractions(notifications);
    }

    @Test
    public void timeoutOrdersAreReadOnlyAfterTheScopedTeamTransitions() {
        when(teams.failScopedTimeoutTeam(any())).thenReturn(1, 0);
        when(orders.listScopedTimeoutTradeNos(any())).thenReturn(List.of("10001", "10002"));

        assertEquals(Optional.of(List.of("10001", "10002")), repository.failTimedOutMallTeam(OWNER, TEAM));
        assertEquals(Optional.empty(), repository.failTimedOutMallTeam(OWNER, TEAM));

        var calls = inOrder(teams, orders);
        calls.verify(teams).failScopedTimeoutTeam(argThat(team -> TEAM.equals(team.getTeamId())
                && OWNER.getMallId().equals(team.getMallId()) && OWNER.getMerchantId().equals(team.getMerchantId())));
        calls.verify(orders).listScopedTimeoutTradeNos(argThat(order -> TEAM.equals(order.getTeamId())
                && OWNER.getMallId().equals(order.getMallId()) && OWNER.getMerchantId().equals(order.getMerchantId())));
        calls.verify(teams).failScopedTimeoutTeam(any());
        verify(orders, times(1)).listScopedTimeoutTradeNos(any());
        verifyNoInteractions(notifications);
    }

    @Test
    public void transitionedTeamCanHaveNoOrdersToIncludeInTheTimeoutEvent() {
        when(teams.failScopedTimeoutTeam(any())).thenReturn(1);
        when(orders.listScopedTimeoutTradeNos(any())).thenReturn(List.of());

        assertEquals(Optional.of(List.of()), repository.failTimedOutMallTeam(OWNER, TEAM));
    }

    @Test
    public void timeoutRefundRejectsTeamAlreadyCompletedBySettlement() {
        when(teams.getScopedTeamForUpdate(any())).thenReturn(GroupBuyTeam.builder().status(1).build());
        RefundOrderEntity refund = RefundOrderEntity.builder().owner(OWNER).teamId(TEAM).orderId(ORDER)
                .userId("user-1").activityId(1L).outTradeNo(OUT_TRADE_NO).timeoutRefund(true).build();

        assertThrows(AppException.class, () -> repository.teamCompletePaidRefund(RefundOrderAggregate.builder()
                .refundOrderEntity(refund).teamProgressVO(TeamProgressVO.builder().completeCount(-1).build()).build()));

        verifyNoInteractions(orders, notifications, internalNotifications);
    }

    private SettleOrderAggregate confirmation() {
        return SettleOrderAggregate.builder().lockOrderEntity(snapshot())
                .orderPaySuccessEntity(OrderPaySuccessEntity.builder().outTradeNoPayTime(PAID_AT).build())
                .build();
    }

    private LockOrderEntity snapshot() {
        return LockOrderEntity.builder().owner(OWNER).teamId(TEAM).orderId(ORDER).build();
    }

    private GroupBuyTeamOrder persisted(OrderStatusEnum status, Date paidAt) {
        return GroupBuyTeamOrder.builder().teamId(TEAM).orderId(ORDER).outTradeNo(OUT_TRADE_NO)
                .payPrice(LOCKED_AMOUNT).createTime(CREATED_AT).outTradeNoPayTime(paidAt).status(status.getCode()).build();
    }
    private static NotifyConfigVO httpTarget() {
        return NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.HTTP).notifyUrl(CALLBACK_URL).build();
    }

    private static NotifyConfigVO mqTarget() {
        return NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.MQ)
                .notifyExchange("mall.trade").notifyMQ("mall-a.result").build();
    }

    @Test
    public void skipKeepsTheLargeTeamAndPriceAndReplaysWithoutAnotherDebit() {
        GroupBuyTeam team = soloTeam();
        GroupBuyTeamOrder paid = leader();
        when(teams.getScopedTeamForUpdate(any())).thenReturn(team);
        when(orders.getScopedOrderForUpdate(any())).thenReturn(paid);
        when(teams.completeBySkipping(any())).thenReturn(1);
        when(orders.getScopedCompleteTeamOrders(any())).thenReturn(List.of(paid));
        when(orders.settlePaidTeamOrders(any())).thenReturn(1);

        repository.skipGroup(originalOrder());
        team.setStatus(1);
        team.setSkipGroup(true);
        paid.setStatus(4);
        repository.skipGroup(originalOrder());

        var sequence = inOrder(skipGroupLedger, orders, notifications);
        sequence.verify(skipGroupLedger).spend("mall-a", "user-1");
        sequence.verify(orders).settlePaidTeamOrders(argThat(key -> TEAM.equals(key.getTeamId())));
        sequence.verify(skipGroupLedger).earn(List.of(paid));
        sequence.verify(notifications).enqueueTeamCompleted(OWNER, 1L, TEAM, List.of(OUT_TRADE_NO), httpTarget());
        verify(skipGroupLedger, times(1)).spend("mall-a", "user-1");
        verify(teams, times(1)).completeBySkipping(any());
        assertEquals(Integer.valueOf(20), team.getTargetCount());
        assertEquals(LOCKED_AMOUNT, paid.getPayPrice());
    }

    @Test
    public void anotherReservationTierOldBringsNewAndUnpaidOrNonLeaderCannotSkip() {
        GroupBuyTeam team = soloTeam();
        GroupBuyTeamOrder order = leader();
        when(teams.getScopedTeamForUpdate(any())).thenReturn(team);
        when(orders.getScopedOrderForUpdate(any())).thenReturn(order);
        team.setLockCount(2);
        rejectsSkip();
        team.setLockCount(1);
        team.setTiered(true);
        rejectsSkip();
        team.setTiered(false);
        team.setEligibilityShopId("shop");
        rejectsSkip();
        team.setEligibilityShopId(null);
        order.setStatus(0);
        rejectsSkip();
        order.setStatus(1);
        order.setIsHeader(0);
        rejectsSkip();
        verify(teams, never()).completeBySkipping(any());
        verify(skipGroupLedger, never()).spend(any(), any());
    }

    @Test
    public void expiredGroupOrConcurrentChangeCannotSpend() {
        when(teams.getScopedTeamForUpdate(any())).thenReturn(soloTeam());
        when(orders.getScopedOrderForUpdate(any())).thenReturn(leader());
        when(teams.completeBySkipping(any())).thenReturn(0);
        rejectsSkip();
        verify(skipGroupLedger, never()).spend(any(), any());
    }

    private void rejectsSkip() {
        assertEquals("E0046", assertThrows(AppException.class, () -> repository.skipGroup(originalOrder())).getCode());
    }

    private GroupBuyTeam soloTeam() {
        return GroupBuyTeam.builder().teamId(TEAM).activityId(1L).status(0)
                .notifyUrl(CALLBACK_URL).tierId(1L).tiered(false).lockCount(1).completeCount(1).targetCount(20).build();
    }

    private GroupBuyTeamOrder leader() {
        GroupBuyTeamOrder order = persisted(OrderStatusEnum.COMPLETE, PAID_AT);
        order.setUserId("user-1");
        order.setIsHeader(1);
        return order;
    }

    private LockOrderEntity originalOrder() {
        LockOrderEntity order = snapshot();
        order.setUserId("user-1");
        order.setOutTradeNo(OUT_TRADE_NO);
        return order;
    }
}
