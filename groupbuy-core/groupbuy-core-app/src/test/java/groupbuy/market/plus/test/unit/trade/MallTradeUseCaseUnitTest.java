package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.entity.GroupBuyTeamEntity;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderPaySuccessEntity;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum;
import groupbuy.market.plus.domain.trade.service.MallTradeQueryService;
import groupbuy.market.plus.domain.trade.service.settle.SettleOrderServiceImpl;
import groupbuy.market.plus.types.exception.AppException;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.trigger.http.TradeController;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.math.BigDecimal;
import java.util.Date;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** 验证商城订单幂等与迟到付款的处理。 */
public class MallTradeUseCaseUnitTest {
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "merchant-a");
    private static final ActivityOwnerVO OTHER = ActivityOwnerVO.merchant("mall-b", "merchant-a");
    private static final Date PAID_AT = new Date(3000);
    private static final BigDecimal LOCKED_PRICE = new BigDecimal("3.00");

    private final TradeRepository repository = mock(TradeRepository.class);
    private final MallTradeQueryService queryService = new MallTradeQueryService();
    private final SettleOrderServiceImpl settleService = new SettleOrderServiceImpl();

    @Before
    public void setUp() {
        ReflectionTestUtils.setField(queryService, "repository", repository);
        ReflectionTestUtils.setField(settleService, "tradeRepository", repository);
    }

    @Test
    public void identicalOrdersInDifferentMallsReplayIndependently() {
        LockOrderEntity first = locked("order-a", OWNER);
        LockOrderEntity second = locked("order-b", OTHER);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(first);
        when(repository.findMallOrder(OTHER, "same-out-no")).thenReturn(second);
        MallTradeQueryService.LockIntent intent =
                new MallTradeQueryService.LockIntent("user", "goods", 10L, null, null, 1L);

        assertEquals("order-a", queryService.findLockReplay(OWNER, "same-out-no", intent).getOrderId());
        assertEquals("order-b", queryService.findLockReplay(OTHER, "same-out-no", intent).getOrderId());
        MallTradeQueryService.LockIntent differentTeam =
                new MallTradeQueryService.LockIntent("user", "goods", 10L, "another-team", null, 1L);
        assertEquals("E0051", assertThrows(AppException.class,
                () -> queryService.findLockReplay(OWNER, "same-out-no", differentTeam)).getCode());
    }

    @Test
    public void existingLockRouteUsesOnlyAuthenticatedMallId() throws Exception {
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(locked("order-a", OWNER));
        TradeController controller = new TradeController();
        ReflectionTestUtils.setField(controller, "mallTradeQueryService", queryService);
        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/lock_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"mallId":"mall-b","merchantId":"merchant-a","userId":"user",
                                 "goodsId":"goods","activityId":10,"outTradeNo":"same-out-no"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.orderId").value("order-a"))
                .andExpect(jsonPath("$.data.tradeOrderStatus").value(0));
        verify(repository, never()).findMallOrder(eq(OTHER), any());
    }

    @Test
    public void closedOrderQueuesRefundOnceAndNeverCountsPaymentTowardTeam() throws Exception {
        LockOrderEntity closed = locked("order-a", OWNER);
        closed.setOrderStatusEnum(OrderStatusEnum.CLOSE);
        LockOrderEntity refunded = locked("order-a", OWNER);
        refunded.setOrderStatusEnum(OrderStatusEnum.REFUND);
        refunded.setOutTradeNoPayTime(PAID_AT);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(closed, refunded);
        when(repository.getTeamById(OWNER, "team")).thenReturn(GroupBuyTeamEntity.builder()
                .teamStatusEnum(TeamStatusEnum.FAIL).build());
        when(repository.refundLatePayment(closed, PAID_AT, LOCKED_PRICE)).thenReturn(true);

        var result = settleService.settleOrder(payment(LOCKED_PRICE));
        assertTrue(result.getRefundRequired());
        assertFalse(result.getIsComplete());
        assertEquals(TeamStatusEnum.FAIL.getStatus(), result.getTeamStatus());
        assertTrue(settleService.settleOrder(payment(LOCKED_PRICE)).getRefundRequired());
        verify(repository, times(1)).refundLatePayment(any(), any(), any());
        verify(repository, never()).settleOrder(any());
    }

    @Test
    public void wrongAmountOrForeignUserCannotChangePaymentState() {
        LockOrderEntity order = locked("order-a", OWNER);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(order);
        BigDecimal reportedAmount = new BigDecimal("3.01");
        assertEquals("E0052", assertThrows(AppException.class,
                () -> settleService.settleOrder(payment(reportedAmount))).getCode());
        verify(repository).recordPaymentMismatch(order, PAID_AT, reportedAmount);

        OrderPaySuccessEntity foreign = payment(LOCKED_PRICE);
        foreign.setUserId("foreign-user");
        assertEquals("E0013", assertThrows(AppException.class,
                () -> settleService.settleOrder(foreign)).getCode());
        verify(repository, never()).settleOrder(any());
        verify(repository, never()).refundLatePayment(any(), any(), any());
    }

    private LockOrderEntity locked(String orderId, ActivityOwnerVO owner) {
        return LockOrderEntity.builder().owner(owner).orderId(orderId).teamId("team").userId("user")
                .externalGoodsId("goods").activityId(10L).outTradeNo("same-out-no").payPrice(LOCKED_PRICE)
                .createTime(new Date(1000)).endTime(new Date(2000)).requestedTierId(1L)
                .orderStatusEnum(OrderStatusEnum.CREATE).build();
    }

    private OrderPaySuccessEntity payment(BigDecimal amount) {
        return OrderPaySuccessEntity.builder().owner(OWNER).userId("user").outTradeNo("same-out-no")
                .outTradeNoPayTime(PAID_AT).paidAmount(amount).build();
    }
}
