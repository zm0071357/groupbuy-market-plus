package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.api.dto.LockOrderRequestDTO;
import groupbuy.market.plus.cases.trade.TradeCaseService;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityVO;
import groupbuy.market.plus.domain.activity.service.IndexGroupBuyMarketService;
import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;
import groupbuy.market.plus.domain.mall.service.MallAccessService;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.aggregate.LockOrderAggregate;
import groupbuy.market.plus.domain.trade.model.entity.CheckSettleEntity;
import groupbuy.market.plus.domain.trade.model.entity.CheckSettleResEntity;
import groupbuy.market.plus.domain.trade.model.entity.CheckLockResEntity;
import groupbuy.market.plus.domain.trade.model.entity.GroupBuyTeamEntity;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderDetailEntity;
import groupbuy.market.plus.domain.trade.model.entity.OrderPaySuccessEntity;
import groupbuy.market.plus.domain.trade.model.entity.UserEntity;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum;
import groupbuy.market.plus.domain.trade.service.MallTradeQueryService;
import groupbuy.market.plus.domain.trade.service.lock.LockOrderService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import groupbuy.market.plus.domain.trade.service.settle.SettleOrderServiceImpl;
import groupbuy.market.plus.domain.trade.service.settle.factory.SettleOrderLinkFactory;
import groupbuy.market.plus.infrastructure.adapter.repository.TradeRepositoryImpl;
import groupbuy.market.plus.infrastructure.id.SnowflakeTeamIdGenerator;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamOrderDao;
import groupbuy.market.plus.infrastructure.dao.MallAccessDao;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.design.framework.link.multition.chain.BusinessLinkedList;
import groupbuy.market.plus.types.exception.AppException;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.trigger.http.TradeController;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.math.BigDecimal;
import java.time.Instant;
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
    private final MallAccessService mallAccess = mock(MallAccessService.class);
    private final MallTradeQueryService queryService = new MallTradeQueryService();
    private final TradeCaseService tradeCaseService = new TradeCaseService();
    private final TradeController controller = new TradeController();
    private final SettleOrderServiceImpl settleService = new SettleOrderServiceImpl();

    @Before
    public void setUp() {
        ReflectionTestUtils.setField(queryService, "repository", repository);
        ReflectionTestUtils.setField(settleService, "tradeRepository", repository);
        ReflectionTestUtils.setField(tradeCaseService, "mallTradeQueryService", queryService);
        ReflectionTestUtils.setField(tradeCaseService, "mallAccessService", mallAccess);
        when(mallAccess.find("mall-a")).thenReturn(new MallConnectionEntity("mall-a", "外部商城", true, null));
        ReflectionTestUtils.setField(controller, "tradeCaseService", tradeCaseService);
    }

    @Test
    public void identicalOrdersInDifferentMallsReplayIndependently() {
        LockOrderEntity first = locked("order-a", OWNER);
        LockOrderEntity second = locked("order-b", OTHER);
        when(repository.findMallOrderForReplay(OWNER, "same-out-no")).thenReturn(first);
        when(repository.findMallOrderForReplay(OTHER, "same-out-no")).thenReturn(second);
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
        when(repository.findMallOrderForReplay(OWNER, "same-out-no")).thenReturn(locked("order-a", OWNER));
        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/lock_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"mallId":"mall-b","merchantId":"merchant-a","userId":"user",
                                 "goodsId":"goods","activityId":10,"outTradeNo":"same-out-no"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.orderId").value("order-a"))
                .andExpect(jsonPath("$.data.tradeOrderStatus").value(0));
        verify(repository, never()).findMallOrderForReplay(eq(OTHER), any());
    }

    @Test
    public void concurrentMallLockReplaysTheOriginalOrderAfterDuplicateWrite() throws Exception {
        LockOrderEntity order = locked("order-a", OWNER);
        when(repository.findMallOrderForReplay(OWNER, "same-out-no")).thenReturn(null, order);
        IndexGroupBuyMarketService trialService = mock(IndexGroupBuyMarketService.class);
        LockOrderService lockService = mock(LockOrderService.class);
        simulateDuplicateLock(trialService, lockService);

        var response = controller.lockMallOrder("mall-a", mallLockRequest());

        assertEquals("0000", response.getCode());
        assertEquals("order-a", response.getData().getOrderId());
        verify(trialService).indexMarketTrial(argThat(product -> OWNER.equals(product.getOwner())
                && ActivityOwnerVO.OPEN_SOURCE.equals(product.getSource())
                && ActivityOwnerVO.OPEN_CHANNEL.equals(product.getChannel())));
        verify(lockService).lockOrder(any(), argThat(team -> Long.valueOf(1L).equals(team.getTierId())
                && "internal-goods".equals(team.getGoodsId())), any());
        verify(repository, times(2)).findMallOrderForReplay(OWNER, "same-out-no");
    }

    @Test
    public void concurrentOpeningReplaysTheSameTeamWhenActivityLimitWasReached() throws Exception {
        LockOrderEntity firstOrder = locked("order-a", OWNER);
        when(repository.findMallOrderForReplay(OWNER, "same-out-no")).thenReturn(null, firstOrder, firstOrder);
        assertConcurrentOpeningReplays("E0008", firstOrder);
    }

    @Test
    public void concurrentOpeningReplaysTheSameTeamWhenUserLockWasBusy() throws Exception {
        LockOrderEntity firstOrder = locked("order-a", OWNER);
        when(repository.findMallOrderForReplay(OWNER, "same-out-no")).thenReturn(null, firstOrder, firstOrder);
        assertConcurrentOpeningReplays("E0031", firstOrder);
    }

    private void assertConcurrentOpeningReplays(String code, LockOrderEntity firstOrder) throws Exception {
        LockOrderService lockService = mock(LockOrderService.class);
        simulateDuplicateLock(mock(IndexGroupBuyMarketService.class), lockService);
        doThrow(new AppException(code)).when(lockService).lockOrder(any(), any(), any());

        var response = controller.lockMallOrder("mall-a", mallLockRequest());
        var repeated = controller.lockMallOrder("mall-a", mallLockRequest());

        assertEquals("0000", response.getCode());
        assertEquals(firstOrder.getTeamId(), response.getData().getTeamId());
        assertEquals(response.getData().getTeamId(), repeated.getData().getTeamId());
        verify(lockService, times(1)).lockOrder(any(), any(), any());
    }

    @Test
    public void concurrentOpeningWithoutACommittedOrderKeepsProcessingResponse() throws Exception {
        LockOrderService lockService = mock(LockOrderService.class);
        simulateDuplicateLock(mock(IndexGroupBuyMarketService.class), lockService);
        doThrow(new AppException("E0031")).when(lockService).lockOrder(any(), any(), any());

        var response = controller.lockMallOrder("mall-a", mallLockRequest());

        assertEquals("E0031", response.getCode());
        assertNull(response.getData());
        verify(repository, times(2)).findMallOrderForReplay(OWNER, "same-out-no");
    }

    @Test
    public void optionalRecheckFailureKeepsProcessingResponse() throws Exception {
        when(repository.findMallOrderForReplay(OWNER, "same-out-no"))
                .thenReturn(null).thenThrow(new IllegalStateException("数据库不可用"));
        LockOrderService lockService = mock(LockOrderService.class);
        simulateDuplicateLock(mock(IndexGroupBuyMarketService.class), lockService);
        doThrow(new AppException("E0031")).when(lockService).lockOrder(any(), any(), any());

        assertEquals("E0031", controller.lockMallOrder("mall-a", mallLockRequest()).getCode());
    }

    @Test
    public void replayLookupFailureKeepsTheOriginalHttpErrorBoundary() throws Exception {
        IllegalStateException unavailable = new IllegalStateException("数据库不可用");
        when(repository.findMallOrderForReplay(OWNER, "same-out-no"))
                .thenReturn(null).thenThrow(unavailable);
        simulateDuplicateLock(mock(IndexGroupBuyMarketService.class), mock(LockOrderService.class));

        assertSame(unavailable, assertThrows(IllegalStateException.class,
                () -> controller.lockMallOrder("mall-a", mallLockRequest())));
    }

    private void simulateDuplicateLock(IndexGroupBuyMarketService trialService, LockOrderService lockService)
            throws Exception {
        when(trialService.indexMarketTrial(any())).thenReturn(TrialBalanceEntity.builder()
                .activityVO(ActivityVO.builder().activityId(10L).build()).goodsId("internal-goods")
                .isEnable(true).build());
        when(lockService.lockOrder(any(), any(), any())).thenThrow(new AppException(ResponseCodeEnum.INDEX_EXCEPTION.getCode()));
        ReflectionTestUtils.setField(tradeCaseService, "indexGroupBuyMarketService", trialService);
        ReflectionTestUtils.setField(tradeCaseService, "lockOrderService", lockService);
    }

    private LockOrderRequestDTO mallLockRequest() {
        LockOrderRequestDTO request = new LockOrderRequestDTO();
        request.setMerchantId("merchant-a");
        request.setUserId("user");
        request.setGoodsId("goods");
        request.setActivityId(10L);
        request.setOutTradeNo("same-out-no");
        request.setTeamResultCallbackUrl("https://mall.example.com/webhooks/groupbuy");
        return request;
    }

    @Test
    public void mallRefundDoesNotReachTheDomainServiceForAnotherUserOrder() throws Exception {
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(locked("order-a", OWNER));
        RefundOrderService refundOrderService = mock(RefundOrderService.class);
        ReflectionTestUtils.setField(tradeCaseService, "refundOrderService", refundOrderService);

        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/refund_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"merchantId":"merchant-a","userId":"another-user","outTradeNo":"same-out-no"}
                                """))
                .andExpect(jsonPath("$.code").value("E0013"));
        verifyNoInteractions(refundOrderService);
    }

    @Test
    public void mallOrderDetailsIncludeTeamAndRefundFromTheSameMerchant() {
        LockOrderEntity order = locked("order-a", OWNER);
        order.setOrderStatusEnum(OrderStatusEnum.REFUND);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(order);
        when(repository.getTeamProgress(OWNER, "team")).thenReturn(TeamProgressVO.builder()
                .status(TeamStatusEnum.COMPLETE_REFUND.getStatus()).build());
        MallTradeNotificationService notifications = mock(MallTradeNotificationService.class);
        Instant refundedAt = Instant.ofEpochMilli(3000);
        when(notifications.getRefundResult(OWNER, "same-out-no"))
                .thenReturn(new MallRefundResultVO("SUCCEEDED", "refund-1", refundedAt));
        ReflectionTestUtils.setField(tradeCaseService, "mallTradeNotificationService", notifications);

        var response = controller.order("mall-a", "merchant-a", "same-out-no");

        assertEquals("0000", response.getCode());
        assertEquals("order-a", response.getData().orderId());
        assertEquals(TeamStatusEnum.COMPLETE_REFUND.getStatus(), response.getData().teamStatus());
        assertEquals("refund-1", response.getData().outRefundNo());
        assertEquals(refundedAt, response.getData().refundCompletedAt());
        verify(notifications).getRefundResult(OWNER, "same-out-no");
    }

    @Test
    public void sameMallShopIdIsUsedDirectlyAndScopedByAuthenticatedMall() throws Exception {
        String shopId = "店/铺,😀";
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();

        for (String mallId : java.util.List.of("mall-a", "mall-b")) {
            ActivityOwnerVO owner = ActivityOwnerVO.merchant(mallId, shopId);
            when(repository.findMallOrderForReplay(owner, "same-out-no")).thenReturn(locked(mallId, owner));

            mvc.perform(post("/trade/lock_order")
                            .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, mallId)
                            .contentType("application/json").content("""
                                    {"merchantId":"店/铺,😀","userId":"user","goodsId":"goods",
                                     "activityId":10,"outTradeNo":"same-out-no"}
                                    """))
                    .andExpect(jsonPath("$.code").value("0000"))
                    .andExpect(jsonPath("$.data.orderId").value(mallId));
        }
    }

    @Test
    public void newOpeningRequiresTeamResultCallbackBeforeTrial() throws Exception {
        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/lock_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"merchantId":"merchant-a","userId":"user","goodsId":"goods",
                                 "activityId":10,"outTradeNo":"new-out-no"}
                                """))
                .andExpect(jsonPath("$.code").value("0002"));
    }

    @Test
    public void mqOpeningReplayUsesTheExistingOrderWithoutRequiringCurrentRoute() throws Exception {
        when(repository.findMallOrderForReplay(OWNER, "same-out-no")).thenReturn(locked("order-a", OWNER));
        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/lock_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"merchantId":"merchant-a","userId":"user","goodsId":"goods","activityId":10,
                                 "outTradeNo":"same-out-no","notifyConfig":{"notifyType":2}}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.orderId").value("order-a"));
    }

    @Test
    public void newMqOpeningPersistsTheAuthenticatedMallsRouteAndNoLegacyDestination() throws Exception {
        TradeRepositoryImpl writes = new TradeRepositoryImpl();
        MallAccessDao malls = mock(MallAccessDao.class);
        GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
        GroupBuyTeamOrderDao orders = mock(GroupBuyTeamOrderDao.class);
        ReflectionTestUtils.setField(writes, "mallAccessDao", malls);
        ReflectionTestUtils.setField(writes, "groupBuyTeamDao", teams);
        ReflectionTestUtils.setField(writes, "teamIdGenerator", new SnowflakeTeamIdGenerator(0, Clock.systemUTC()));
        ReflectionTestUtils.setField(writes, "groupBuyTeamOrderDao", orders);
        ReflectionTestUtils.setField(writes, "teamSuccessTopic", "legacy.success");
        ReflectionTestUtils.setField(writes, "orderRefundTopic", "legacy.refund");
        ReflectionTestUtils.setField(writes, "headerRefundTopic", "legacy.header");
        when(malls.lockEnabledMall("mall-a")).thenReturn(1);

        IndexGroupBuyMarketService trial = mock(IndexGroupBuyMarketService.class);
        LockOrderService locks = mock(LockOrderService.class);
        when(trial.indexMarketTrial(any())).thenReturn(TrialBalanceEntity.builder()
                .activityVO(ActivityVO.builder().activityId(10L).target(3).validTime(15).build())
                .goodsId("internal-goods").originalPrice(new BigDecimal("5.00"))
                .payPrice(LOCKED_PRICE).isEnable(true).build());
        when(locks.lockOrder(any(), any(), any())).thenAnswer(call -> writes.lockOrder(LockOrderAggregate.builder()
                .userEntity(call.getArgument(0)).groupBuyTeamEntity(call.getArgument(1))
                .orderDetailEntity(call.getArgument(2)).checkLockResEntity(CheckLockResEntity.builder().isHeader(true).build())
                .build()));
        ReflectionTestUtils.setField(tradeCaseService, "indexGroupBuyMarketService", trial);
        ReflectionTestUtils.setField(tradeCaseService, "lockOrderService", locks);
        when(mallAccess.find("mall-a")).thenReturn(new MallConnectionEntity("mall-a", "内部商城", true, null,
                MallScope.INTERNAL, new MallNotificationConfigVO("MQ", null, "mall.events", "mall-a.trade")));

        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/lock_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"mallId":"mall-b","merchantId":"merchant-a","userId":"user","goodsId":"goods",
                                 "activityId":10,"outTradeNo":"new-out-no"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"));

        var sequence = inOrder(teams, orders);
        sequence.verify(teams).insert(argThat(team -> "MQ".equals(team.getNotifyType())
                && "mall.events".equals(team.getNotifyExchange()) && "mall-a.trade".equals(team.getNotifyMQ())
                && team.getNotifyUrl() == null && team.getRefundNotifyMQ() == null
                && team.getHeaderRefundNotifyUrl() == null && team.getHeaderRefundNotifyMQ() == null));
        sequence.verify(orders).insert(any());
    }

    @Test
    public void cannotBindDedicatedTestAddressToAnActualTeam() {
        IndexGroupBuyMarketService trial = mock(IndexGroupBuyMarketService.class);
        ReflectionTestUtils.setField(tradeCaseService,"indexGroupBuyMarketService",trial);
        var request = mallLockRequest();
        request.setTeamResultCallbackUrl("https://mall.example.com/groupbuy/trade/test-notify");
        assertEquals("0002", controller.lockMallOrder("mall-a",request).getCode());
        verifyNoInteractions(trial);
    }

    @Test
    public void externalMallCannotOpenMqTeam() {
        IndexGroupBuyMarketService trial = mock(IndexGroupBuyMarketService.class);
        ReflectionTestUtils.setField(tradeCaseService, "indexGroupBuyMarketService", trial);
        LockOrderRequestDTO request = mallLockRequest();
        request.setTeamResultCallbackUrl(null);
        request.setNotifyMQ();

        assertEquals("0002", controller.lockMallOrder("mall-a", request).getCode());
        verifyNoInteractions(trial);
    }

    @Test
    public void mallRequestCannotChooseAnMqRouteOrOverrideTheJoinedTeamMode() {
        LockOrderRequestDTO request = mallLockRequest();
        request.setNotifyMQ();
        assertEquals("0002", controller.lockMallOrder("mall-a", request).getCode());

        request.setTeamResultCallbackUrl(null);
        request.getNotifyConfig().setNotifyMQ("mall-b.trade");
        assertEquals("0002", controller.lockMallOrder("mall-a", request).getCode());

        request.getNotifyConfig().setNotifyMQ(null);
        request.setTeamId("existing-team");
        assertEquals("0002", controller.lockMallOrder("mall-a", request).getCode());
    }

    @Test
    public void unconfiguredInternalMallCannotOpenTeamEvenWhenRequestProvidesCallback() {
        IndexGroupBuyMarketService trial = mock(IndexGroupBuyMarketService.class);
        ReflectionTestUtils.setField(tradeCaseService, "indexGroupBuyMarketService", trial);
        when(mallAccess.find("mall-a")).thenReturn(new MallConnectionEntity("mall-a", "内部商城", true, null,
                MallScope.INTERNAL, new MallNotificationConfigVO("HTTP", null, null, null)));

        LockOrderRequestDTO request = mallLockRequest();
        assertEquals("0002", controller.lockMallOrder("mall-a", request).getCode());
        request.setTeamResultCallbackUrl(null);
        assertEquals("0002", controller.lockMallOrder("mall-a", request).getCode());
        verifyNoInteractions(trial);
    }

    @Test
    public void internalMqMallCannotOverrideItsConfiguredTransport() {
        when(mallAccess.find("mall-a")).thenReturn(new MallConnectionEntity("mall-a", "内部商城", true, null,
                MallScope.INTERNAL, new MallNotificationConfigVO("MQ", null, "mall.events", "mall-a.trade")));
        assertEquals("0002", controller.lockMallOrder("mall-a", mallLockRequest()).getCode());
    }

    @Test
    public void disabledLockReplayConflictUsesBusinessResponse() throws Exception {
        IndexGroupBuyMarketService trial = mock(IndexGroupBuyMarketService.class);
        ReflectionTestUtils.setField(tradeCaseService, "indexGroupBuyMarketService", trial);
        when(repository.findMallOrderForReplay(OWNER, "new-out-no"))
                .thenReturn(null).thenThrow(new AppException("E0051"));
        when(trial.indexMarketTrial(any())).thenThrow(new AppException("E0056", "商城已停用"));
        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/lock_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"merchantId":"merchant-a","userId":"user","goodsId":"goods",
                                 "activityId":10,"outTradeNo":"new-out-no",
                                 "teamResultCallbackUrl":"https://mall.example.com/webhooks/groupbuy"}
                                """))
                .andExpect(jsonPath("$.code").value("E0051"));
    }

    @Test
    public void disabledMallCannotPersistNewOpeningOrJoin() {
        TradeRepositoryImpl writes = new TradeRepositoryImpl();
        MallAccessDao mallDao = mock(MallAccessDao.class);
        GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
        GroupBuyTeamOrderDao orders = mock(GroupBuyTeamOrderDao.class);
        ReflectionTestUtils.setField(writes, "mallAccessDao", mallDao);
        ReflectionTestUtils.setField(writes, "groupBuyTeamDao", teams);
        ReflectionTestUtils.setField(writes, "groupBuyTeamOrderDao", orders);
        when(mallDao.lockEnabledMall("mall-a")).thenReturn(0);

        assertEquals("E0056", assertThrows(AppException.class, () -> writes.lockOrder(lockAggregate(null))).getCode());
        assertEquals("E0056", assertThrows(AppException.class, () -> writes.lockOrder(lockAggregate("team"))).getCode());
        verifyNoInteractions(teams, orders);
    }

    @Test
    public void openingPersistsTheTeamCallbackBeforeWritingTheOrder() {
        TradeRepositoryImpl writes = new TradeRepositoryImpl();
        MallAccessDao mallDao = mock(MallAccessDao.class);
        GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
        GroupBuyTeamOrderDao orders = mock(GroupBuyTeamOrderDao.class);
        ReflectionTestUtils.setField(writes, "mallAccessDao", mallDao);
        ReflectionTestUtils.setField(writes, "groupBuyTeamDao", teams);
        ReflectionTestUtils.setField(writes, "teamIdGenerator", new SnowflakeTeamIdGenerator(0, Clock.systemUTC()));
        ReflectionTestUtils.setField(writes, "groupBuyTeamOrderDao", orders);
        when(mallDao.lockEnabledMall("mall-a")).thenReturn(1);

        LockOrderEntity result = writes.lockOrder(lockAggregate(null));
        var sequence = inOrder(mallDao, teams, orders);
        sequence.verify(mallDao).lockEnabledMall("mall-a");
        sequence.verify(teams).insert(argThat(team -> result.getTeamId().equals(team.getTeamId())
                && "https://mall.example.com/webhooks/groupbuy".equals(team.getNotifyUrl())));
        sequence.verify(orders).insert(argThat(order -> result.getTeamId().equals(order.getTeamId())));
    }

    private LockOrderAggregate lockAggregate(String teamId) {
        return LockOrderAggregate.builder()
                .userEntity(UserEntity.builder().userId("user").build())
                .groupBuyTeamEntity(GroupBuyTeamEntity.builder().owner(OWNER).activityId(10L)
                        .teamId(teamId).targetCount(3).validTime(15)
                        .notifyConfigVO(NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.HTTP)
                                .notifyUrl("https://mall.example.com/webhooks/groupbuy").build()).build())
                .orderDetailEntity(OrderDetailEntity.builder().originalPrice(new BigDecimal("5.00"))
                        .payPrice(LOCKED_PRICE).outTradeNo("new-out-no").build())
                .checkLockResEntity(CheckLockResEntity.builder().isHeader(teamId == null).build())
                .build();
    }

    @Test
    public void settlementRouteAcceptsPaymentConfirmationWithoutAmount() throws Exception {
        LockOrderEntity paid = locked("order-a", OWNER);
        paid.setOrderStatusEnum(OrderStatusEnum.COMPLETE);
        paid.setOutTradeNoPayTime(PAID_AT);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(paid);
        ReflectionTestUtils.setField(controller, "settleOrderService", settleService);

        MockMvcBuilders.standaloneSetup(controller).build().perform(post("/trade/settle_order")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"merchantId":"merchant-a","userId":"user","outTradeNo":"same-out-no",
                                 "outTradeNoPayTime":"1970-01-01T00:00:03.000+00:00"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.orderStatus").value(1))
                .andExpect(jsonPath("$.data.isComplete").value(false));
        verify(repository, never()).settleOrder(any());
    }

    @Test
    public void latePaymentRecordsTimeOnceAndKeepsOrderClosed() throws Exception {
        LockOrderEntity closed = locked("order-a", OWNER);
        closed.setOrderStatusEnum(OrderStatusEnum.CLOSE);
        LockOrderEntity reported = locked("order-a", OWNER);
        reported.setOrderStatusEnum(OrderStatusEnum.CLOSE);
        reported.setOutTradeNoPayTime(PAID_AT);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(closed, reported);
        when(repository.getTeamById(OWNER, "team")).thenReturn(GroupBuyTeamEntity.builder()
                .teamStatusEnum(TeamStatusEnum.FAIL).build());
        when(repository.recordLatePayment(closed, PAID_AT)).thenReturn(true);

        var result = settleService.settleOrder(payment());
        assertTrue(result.getRefundRequired());
        assertFalse(result.getIsComplete());
        assertEquals(OrderStatusEnum.CLOSE.getCode(), result.getOrderStatus());
        assertEquals(TeamStatusEnum.FAIL.getStatus(), result.getTeamStatus());
        assertTrue(settleService.settleOrder(payment()).getRefundRequired());
        verify(repository, times(1)).recordLatePayment(any(), any());
        verify(repository, never()).settleOrder(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void latePaymentCanFinalizeAnEligibleVirtualTeamBeforeScheduledScan() throws Exception {
        LockOrderEntity awaiting = locked("order-a", OWNER);
        LockOrderEntity closed = locked("order-a", OWNER);
        closed.setOrderStatusEnum(OrderStatusEnum.CLOSE);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(awaiting, closed);
        when(repository.getTeamById(OWNER, "team")).thenReturn(GroupBuyTeamEntity.builder()
                .teamStatusEnum(TeamStatusEnum.COMPLETE).build());
        when(repository.completeExpiredVirtualTeam(OWNER, "team")).thenReturn(true);
        when(repository.recordLatePayment(closed, PAID_AT)).thenReturn(true);
        BusinessLinkedList<CheckSettleEntity, SettleOrderLinkFactory.DynamicContext, CheckSettleResEntity> link =
                mock(BusinessLinkedList.class);
        ReflectionTestUtils.setField(settleService, "settleOrderLink", link);
        when(link.apply(any(), any())).thenThrow(new AppException(ResponseCodeEnum.E0016.getCode()));

        var result = settleService.settleOrder(payment());

        assertTrue(result.getRefundRequired());
        assertEquals(OrderStatusEnum.CLOSE.getCode(), result.getOrderStatus());
        assertEquals(TeamStatusEnum.COMPLETE.getStatus(), result.getTeamStatus());
        var sequence = inOrder(repository);
        sequence.verify(repository).completeExpiredVirtualTeam(OWNER, "team");
        sequence.verify(repository).recordLatePayment(closed, PAID_AT);
    }

    @Test
    public void foreignUserCannotChangePaymentState() {
        LockOrderEntity order = locked("order-a", OWNER);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(order);
        OrderPaySuccessEntity foreign = payment();
        foreign.setUserId("foreign-user");
        assertEquals("E0013", assertThrows(AppException.class,
                () -> settleService.settleOrder(foreign)).getCode());
        verify(repository, never()).settleOrder(any());
        verify(repository, never()).recordLatePayment(any(), any());
    }

    private LockOrderEntity locked(String orderId, ActivityOwnerVO owner) {
        return LockOrderEntity.builder().owner(owner).orderId(orderId).teamId("team").userId("user")
                .externalGoodsId("goods").activityId(10L).outTradeNo("same-out-no").payPrice(LOCKED_PRICE)
                .createTime(new Date(1000)).endTime(new Date(2000)).requestedTierId(1L)
                .orderStatusEnum(OrderStatusEnum.CREATE).build();
    }

    private OrderPaySuccessEntity payment() {
        return OrderPaySuccessEntity.builder().owner(OWNER).userId("user").outTradeNo("same-out-no")
                .outTradeNoPayTime(PAID_AT).build();
    }

    @Test
    public void settledPaymentReplaysWithoutTriggeringAnotherTeamEvent() throws Exception {
        LockOrderEntity settled = locked("order-a", OWNER);
        settled.setOrderStatusEnum(OrderStatusEnum.SETTLED);
        settled.setOutTradeNoPayTime(PAID_AT);
        when(repository.findMallOrder(OWNER, "same-out-no")).thenReturn(settled);
        when(repository.getTeamById(OWNER, "team")).thenReturn(GroupBuyTeamEntity.builder()
                .teamStatusEnum(TeamStatusEnum.COMPLETE).build());
        var result = settleService.settleOrder(payment());
        assertEquals(Integer.valueOf(4), result.getOrderStatus());
        assertFalse(result.getIsComplete());
        verify(repository, never()).settleOrder(any());
    }
}
