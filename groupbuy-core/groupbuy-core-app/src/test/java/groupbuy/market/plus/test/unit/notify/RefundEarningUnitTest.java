package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.infrastructure.adapter.repository.MallTradeNotificationRepositoryImpl;
import groupbuy.market.plus.infrastructure.adapter.repository.SkipGroupLedger;
import groupbuy.market.plus.infrastructure.dao.MallNotifyTaskDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamOrderDao;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeamOrder;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Date;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** 退款请求的首次成功回执才扣回累计。 */
public class RefundEarningUnitTest {
    @Test
    public void directRefundRequiresAPaidRefundedOrderAndReversesOnlyOnce() {
        GroupBuyTeamOrderDao orders = mock(GroupBuyTeamOrderDao.class);
        SkipGroupLedger ledger = mock(SkipGroupLedger.class);
        MallTradeNotificationRepositoryImpl repository = new MallTradeNotificationRepositoryImpl();
        ReflectionTestUtils.setField(repository, "dao", mock(MallNotifyTaskDao.class));
        ReflectionTestUtils.setField(repository, "orders", orders);
        ReflectionTestUtils.setField(repository, "skipGroupLedger", ledger);
        MallTradeNotificationService service = new MallTradeNotificationService();
        ReflectionTestUtils.setField(service, "repository", repository);
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall", "merchant");
        Instant time = Instant.ofEpochMilli(2345);
        assertThrows(AppException.class, () -> service.reportRefundResult(owner, "t1", null, "FAILED", null, null));
        assertThrows(AppException.class, () -> service.reportRefundResult(owner, "t1", null, "SUCCEEDED", "r", time));
        verifyNoInteractions(ledger);
        var order = GroupBuyTeamOrder.builder().orderId("o1").outTradeNo("t1").outTradeNoPayTime(new Date(1000)).build();
        when(orders.lockRefundedMallOrder(any())).thenReturn(order);
        when(orders.confirmMallRefund(any())).thenReturn(1);
        service.reportRefundResult(owner, "t1", null, "SUCCEEDED", "r", time);
        order.setOutRefundNo("r");
        order.setOutRefundNoCompleteTime(new Date(2000));
        service.reportRefundResult(owner, "t1", null, "SUCCEEDED", "r", time);
        assertEquals("E0014", assertThrows(AppException.class, () ->
                service.reportRefundResult(owner, "t1", null, "SUCCEEDED", "r2", time)).getCode());
        verify(orders).confirmMallRefund(argThat(key -> owner.getMallId().equals(key.getMallId())
                && owner.getMerchantId().equals(key.getMerchantId()) && "o1".equals(key.getOrderId())
                && new Date(2000).equals(key.getOutRefundNoCompleteTime())));
        verify(ledger).revokeEarning("o1");
    }

    @Test
    public void failureAndDuplicateSuccessNeverRevokeAgain() {
        MallNotifyTaskDao dao = mock(MallNotifyTaskDao.class);
        SkipGroupLedger ledger = mock(SkipGroupLedger.class);
        MallTradeNotificationRepositoryImpl repository = new MallTradeNotificationRepositoryImpl();
        ReflectionTestUtils.setField(repository, "dao", dao);
        ReflectionTestUtils.setField(repository, "skipGroupLedger", ledger);
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall", "merchant");
        Instant time = Instant.ofEpochMilli(2000);
        when(dao.completeRefund("mall", "merchant", "t1", "MALL_REFUND:o1", "FAILED", null, null)).thenReturn(1);
        assertTrue(repository.completeRefund(owner, "MALL_REFUND:o1", "t1", new MallRefundResultVO("FAILED", null, null)));
        verifyNoInteractions(ledger);

        when(dao.completeRefund("mall", "merchant", "t2", "MALL_REFUND:o2", "SUCCEEDED", "r", Date.from(time)))
                .thenReturn(1, 0);
        MallRefundResultVO success = new MallRefundResultVO("SUCCEEDED", "r", time);
        assertTrue(repository.completeRefund(owner, "MALL_REFUND:o2", "t2", success));
        assertFalse(repository.completeRefund(owner, "MALL_REFUND:o2", "t2", success));
        verify(ledger, times(1)).revokeEarning("o2");
    }
}
