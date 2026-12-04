package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.aggregate.RefundOrderAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.SettleOrderAggregate;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderPaySuccessEntity;
import groupbuy.market.plus.domain.trade.model.entity.RefundOrderEntity;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.infrastructure.adapter.repository.TradeRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamOrderDao;
import groupbuy.market.plus.infrastructure.dao.NotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeam;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeamOrder;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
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
import static org.mockito.Mockito.when;

/** 锁定组队和商城订单后，提交成团或迟到付款退款通知。 */
public class MallTradeRepositoryUnitTest {
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "seller-a");
    private static final String TEAM = "TEAM00000001";
    private static final String ORDER = "ORDER000000000001";
    private static final String OUT_TRADE_NO = "10001";
    private static final Date CREATED_AT = new Date(1000);
    private static final Date PAID_AT = new Date(2000);
    private static final Date DEADLINE = new Date(3000);
    private static final BigDecimal LOCKED_AMOUNT = new BigDecimal("52.00");

    private final GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
    private final GroupBuyTeamOrderDao orders = mock(GroupBuyTeamOrderDao.class);
    private final NotifyTaskDao internalNotifications = mock(NotifyTaskDao.class);
    private final MallTradeNotificationService notifications = mock(MallTradeNotificationService.class);
    private final TradeRepositoryImpl repository = new TradeRepositoryImpl();

    @Before
    public void prepare() {
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", teams);
        ReflectionTestUtils.setField(repository, "groupBuyTeamOrderDao", orders);
        ReflectionTestUtils.setField(repository, "notifyTaskDao", internalNotifications);
        ReflectionTestUtils.setField(repository, "mallTradeNotificationService", notifications);
        when(teams.getScopedTeamForUpdate(any())).thenReturn(GroupBuyTeam.builder()
                .teamId(TEAM).activityId(1L).status(0).endTime(DEADLINE).build());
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
    public void finalScopedPaymentLocksTeamBeforeOrderAndWritesOneMallEvent() {
        GroupBuyTeamOrder awaiting = persisted(OrderStatusEnum.CREATE, null);
        GroupBuyTeamOrder paid = persisted(OrderStatusEnum.COMPLETE, PAID_AT);
        when(orders.getScopedOrderForUpdate(any())).thenReturn(awaiting, paid);
        when(orders.updateScopedOrderStatusComplete(any())).thenReturn(1);
        when(teams.incrementScopedCompleteCount(any())).thenReturn(1);
        when(teams.completeScopedTeam(any())).thenReturn(1);
        when(orders.getScopedCompleteTeamOrders(any())).thenReturn(List.of(paid));
        SettleOrderAggregate first = confirmation(LOCKED_AMOUNT);

        assertNotNull(repository.settleOrder(first));
        assertNull(repository.settleOrder(first));

        var sequence = inOrder(teams, orders, notifications);
        sequence.verify(teams).getScopedTeamForUpdate(argThat(team ->
                TEAM.equals(team.getTeamId()) && "mall-a".equals(team.getMallId()) && "seller-a".equals(team.getMerchantId())));
        sequence.verify(orders).getScopedOrderForUpdate(argThat(order ->
                ORDER.equals(order.getOrderId()) && TEAM.equals(order.getTeamId()) && "mall-a".equals(order.getMallId())));
        sequence.verify(orders).updateScopedOrderStatusComplete(any());
        sequence.verify(teams).incrementScopedCompleteCount(any());
        sequence.verify(notifications).enqueueTeamCompleted(OWNER, 1L, TEAM, List.of(OUT_TRADE_NO));
        verify(orders, times(1)).updateScopedOrderStatusComplete(any());
    }

    @Test
    public void rejectsAmountMismatchBeforeMutatingOrder() {
        when(orders.getScopedOrderForUpdate(any())).thenReturn(persisted(OrderStatusEnum.CREATE, null));

        AppException failure = assertThrows(AppException.class, () -> repository.settleOrder(confirmation(BigDecimal.ONE)));
        assertEquals("E0052", failure.getCode());
        verify(orders, never()).updateScopedOrderStatusComplete(any());
    }

    @Test
    public void discrepancyWritesOnlyTheOwnedOrderAndPreservesRawReportedTime() {
        Date rawTime = new Date(2123);
        BigDecimal reported = new BigDecimal("52.01");

        repository.recordPaymentMismatch(snapshot(), rawTime, reported);

        verify(orders).recordScopedPaymentMismatch(argThat(order -> ORDER.equals(order.getOrderId())
                && TEAM.equals(order.getTeamId()) && "mall-a".equals(order.getMallId()) && "seller-a".equals(order.getMerchantId())
                && rawTime.equals(order.getReportedPaidAt()) && reported.equals(order.getReportedPaidAmount())));
    }

    @Test
    public void rejectsPaymentPastDeadlineEvenInTheSameSecond() {
        when(orders.getScopedOrderForUpdate(any())).thenReturn(persisted(OrderStatusEnum.CREATE, null));
        SettleOrderAggregate late = confirmation(LOCKED_AMOUNT);
        late.getOrderPaySuccessEntity().setOutTradeNoPayTime(new Date(DEADLINE.getTime() + 1));

        AppException failure = assertThrows(AppException.class, () -> repository.settleOrder(late));

        assertEquals("E0016", failure.getCode());
        verify(orders, never()).updateScopedOrderStatusComplete(any());
    }

    @Test
    public void latePaymentRecordsRefundOnceWithoutReopeningTeam() {
        when(orders.getScopedOrderForUpdate(any()))
                .thenReturn(persisted(OrderStatusEnum.CLOSE, null), persisted(OrderStatusEnum.REFUND, PAID_AT));
        when(orders.recordScopedLatePayment(any())).thenReturn(1);

        Date paidAtWithMilliseconds = new Date(PAID_AT.getTime() + 123);
        assertTrue(repository.refundLatePayment(snapshot(), paidAtWithMilliseconds, LOCKED_AMOUNT));
        assertTrue(repository.refundLatePayment(snapshot(), paidAtWithMilliseconds, LOCKED_AMOUNT));

        verify(orders, times(1)).recordScopedLatePayment(argThat(order -> PAID_AT.equals(order.getOutTradeNoPayTime())));
        verify(notifications, times(1)).enqueueOrderRefund(OWNER, 1L, TEAM, ORDER, OUT_TRADE_NO, LOCKED_AMOUNT);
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
                && "seller-a".equals(order.getMerchantId())));
        verify(notifications).enqueueOrderClose(OWNER, 1L, TEAM, ORDER, OUT_TRADE_NO);
        verify(internalNotifications).insert(argThat(task -> task.getParameterJson().contains("\"mallId\":\"mall-a\"")));
    }

    private SettleOrderAggregate confirmation(BigDecimal amount) {
        return SettleOrderAggregate.builder().lockOrderEntity(snapshot())
                .orderPaySuccessEntity(OrderPaySuccessEntity.builder().outTradeNoPayTime(PAID_AT).paidAmount(amount).build())
                .build();
    }

    private LockOrderEntity snapshot() {
        return LockOrderEntity.builder().owner(OWNER).teamId(TEAM).orderId(ORDER).build();
    }

    private GroupBuyTeamOrder persisted(OrderStatusEnum status, Date paidAt) {
        return GroupBuyTeamOrder.builder().teamId(TEAM).orderId(ORDER).outTradeNo(OUT_TRADE_NO)
                .payPrice(LOCKED_AMOUNT).createTime(CREATED_AT).outTradeNoPayTime(paidAt).status(status.getCode()).build();
    }
}
