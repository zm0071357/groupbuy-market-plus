package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort.CustomerProfile;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerRulePort;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.model.valobj.ActivityStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.domain.trade.model.valobj.InviteStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum;
import groupbuy.market.plus.domain.trade.service.lock.CustomerEligibilityService;
import groupbuy.market.plus.domain.trade.service.lock.factory.LockOrderLinkFactory;
import groupbuy.market.plus.domain.trade.service.lock.filter.*;
import groupbuy.market.plus.types.design.framework.link.multition.chain.BusinessLinkedList;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 锁单责任链单元测试 - 使用真实过滤节点组装，仅模拟仓储
 * 覆盖：仅凭邀请码参团、邀请码与组队不一致、组队过期 / 已完成 / 不属于本活动、通过自己的邀请码参加自己所在的组队
 */
@RunWith(MockitoJUnitRunner.class)
public class LockOrderLinkUnitTest {

    private static final String GOODS_ID = "9890001";
    private static final Long ACTIVITY_ID = 100123L;
    private static final String TEAM_ID = "TEAM12345678";
    private static final String INVITE_ID = "INVITE001";
    private static final String USER_ID = "user02";
    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final Instant REGISTERED_SEVEN_DAYS_AGO = NOW.minus(7, ChronoUnit.DAYS);
    private static final Instant RECENTLY_REGISTERED = REGISTERED_SEVEN_DAYS_AGO.plusNanos(1);

    @Mock
    private TradeRepository tradeRepository;

    @Mock
    private CustomerProfilePort customerProfiles;

    @Mock
    private CustomerRulePort customerRules;

    private BusinessLinkedList<CheckLockEntity, LockOrderLinkFactory.DynamicContext, CheckLockResEntity> lockOrderLink;

    @Before
    public void setUp() {
        ActivityFilter activityFilter = new ActivityFilter();
        InviteFilter inviteFilter = new InviteFilter();
        TeamFilter teamFilter = new TeamFilter();
        UserFilter userFilter = new UserFilter();
        TeamStockFilter teamStockFilter = new TeamStockFilter();
        for (Object filter : new Object[]{activityFilter, inviteFilter, teamFilter, userFilter, teamStockFilter}) {
            ReflectionTestUtils.setField(filter, "tradeRepository", tradeRepository);
        }
        CustomerEligibilityService eligibility = new CustomerEligibilityService();
        ReflectionTestUtils.setField(eligibility, "customerProfilePort", customerProfiles);
        ReflectionTestUtils.setField(eligibility, "customerRulePort", customerRules);
        ReflectionTestUtils.setField(eligibility, "clock", Clock.fixed(NOW, ZoneOffset.UTC));
        CustomerEligibilityFilter customerFilter = new CustomerEligibilityFilter();
        ReflectionTestUtils.setField(customerFilter, "customerEligibilityService", eligibility);
        lockOrderLink = new LockOrderLinkFactory().lockOrderLink(activityFilter, inviteFilter, teamFilter,
                userFilter, customerFilter, teamStockFilter);

        ActivityEntity activityEntity = new ActivityEntity();
        activityEntity.setActivityId(ACTIVITY_ID);
        activityEntity.setActivityStatusEnum(ActivityStatusEnum.EFFECTIVE);
        activityEntity.setStartTime(new Date(System.currentTimeMillis() - 3600_000));
        activityEntity.setEndTime(new Date(System.currentTimeMillis() + 3600_000));
        activityEntity.setTakeLimitCount(10);
        activityEntity.setTarget(3);
        activityEntity.setValidTime(15);
        lenient().when(tradeRepository.getActivityById(ACTIVITY_ID)).thenReturn(activityEntity);
        lenient().when(tradeRepository.checkUserTakeActivityCount(ACTIVITY_ID, USER_ID)).thenReturn(0);
        lenient().when(tradeRepository.getInvite(INVITE_ID)).thenReturn(InviteEntity.builder()
                .inviteId(INVITE_ID)
                .inviteUserId("user01")
                .teamId(TEAM_ID)
                .inviteStatusEnum(InviteStatusEnum.AVAILABLE)
                .endTime(new Date(System.currentTimeMillis() + 600_000))
                .build());
        lenient().when(tradeRepository.getTeamById(TEAM_ID)).thenReturn(buildTeam(ACTIVITY_ID, TeamStatusEnum.PROGRESS, 600_000));
        lenient().when(tradeRepository.occupyTeamStock(anyInt(), anyInt(), anyString(), anyString())).thenReturn(true);
    }

    @Test
    public void test_inviteOnly_joinInviteTeam() throws Exception {
        when(tradeRepository.checkUserTakeTeamCount(TEAM_ID, USER_ID)).thenReturn(0);
        CheckLockEntity checkLockEntity = buildCheckLock(null, INVITE_ID);

        CheckLockResEntity result = lockOrderLink.apply(checkLockEntity, new LockOrderLinkFactory.DynamicContext());

        // 组队由邀请码补全，按团员参团并记录邀请人
        Assert.assertEquals(TEAM_ID, checkLockEntity.getTeamId());
        Assert.assertFalse(result.getIsHeader());
        Assert.assertEquals("user01", result.getInviteUserId());
        Assert.assertEquals(LockOrderLinkFactory.getTeamStockRecoverKey(ACTIVITY_ID, TEAM_ID), result.getTeamStockRecoverKey());
    }

    @Test
    public void test_inviteTeamMismatch_reject() {
        assertReject(buildCheckLock("TEAM87654321", INVITE_ID), ResponseCodeEnum.E0028);
        verify(tradeRepository, never()).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());
    }

    @Test
    public void test_selfInvite_rejectByUserFilter() {
        // 用户已在该组队中，仅凭邀请码再次参团同样被「不可参与同一个组队」拦截
        when(tradeRepository.checkUserTakeTeamCount(TEAM_ID, USER_ID)).thenReturn(1);
        assertReject(buildCheckLock(null, INVITE_ID), ResponseCodeEnum.E0009);
    }

    @Test
    public void test_teamExpired_reject() {
        when(tradeRepository.getTeamById(TEAM_ID)).thenReturn(buildTeam(ACTIVITY_ID, TeamStatusEnum.PROGRESS, -1000));
        assertReject(buildCheckLock(TEAM_ID, null), ResponseCodeEnum.E0029);
    }

    @Test
    public void test_teamCompleted_reject() {
        when(tradeRepository.getTeamById(TEAM_ID)).thenReturn(buildTeam(ACTIVITY_ID, TeamStatusEnum.COMPLETE, 600_000));
        assertReject(buildCheckLock(TEAM_ID, null), ResponseCodeEnum.E0029);
    }

    @Test
    public void test_teamOfOtherActivity_reject() {
        when(tradeRepository.getTeamById(TEAM_ID)).thenReturn(buildTeam(999999L, TeamStatusEnum.PROGRESS, 600_000));
        assertReject(buildCheckLock(TEAM_ID, null), ResponseCodeEnum.E0030);
    }

    @Test
    public void test_teamNotExist_reject() {
        when(tradeRepository.getTeamById(TEAM_ID)).thenReturn(null);
        assertReject(buildCheckLock(TEAM_ID, null), ResponseCodeEnum.E0015);
    }

    @Test
    public void test_header_noTeamCheck() throws Exception {
        CheckLockResEntity result = lockOrderLink.apply(buildCheckLock(null, null), new LockOrderLinkFactory.DynamicContext());

        Assert.assertTrue(result.getIsHeader());
        verify(tradeRepository, never()).getTeamById(anyString());
        verifyNoInteractions(customerProfiles);
    }

    @Test
    public void rejectsOtherGoodsBeforeStockReservationForTeamAndInvite() {
        CheckLockEntity direct = buildCheckLock(TEAM_ID, null);
        CheckLockEntity invite = buildCheckLock(null, INVITE_ID);
        direct.setGoodsId("9890002");
        invite.setGoodsId("9890002");

        assertReject(direct, ResponseCodeEnum.E0034);
        assertReject(invite, ResponseCodeEnum.E0034);
        verify(tradeRepository, never()).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());
    }

    @Test
    public void offlineActivityRejectsOpeningAndJoiningAnExistingTeam() throws Exception {
        ActivityEntity activity = tradeRepository.getActivityById(ACTIVITY_ID);
        activity.setOpeningEnabled(false);
        activity.setEndTime(new Date(System.currentTimeMillis() - 1_000));

        assertReject(buildCheckLock(null, null), ResponseCodeEnum.E0038);
        assertReject(buildCheckLock(null, INVITE_ID), ResponseCodeEnum.E0038);
        assertReject(buildCheckLock(TEAM_ID, null), ResponseCodeEnum.E0038);
    }

    @Test
    public void opensAtSevenDaysOrOnFourthCompletedOrder() throws Exception {
        CheckLockEntity opening = buildCheckLock(null, null);
        opening.setEligibilityShopId("shop-a");
        opening.setOutTradeNo("current-order");
        when(customerProfiles.findByUserId(USER_ID)).thenReturn(
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 3)),
                Optional.of(new CustomerProfile(REGISTERED_SEVEN_DAYS_AGO, 0)),
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 4)));

        assertReject(opening, ResponseCodeEnum.E0047);
        Assert.assertTrue(lockOrderLink.apply(opening, new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        Assert.assertTrue(lockOrderLink.apply(opening, new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        verify(customerProfiles, times(3)).findByUserId(USER_ID);
    }

    @Test
    public void existingEnabledTeamChecksPlatformProfileForDirectAndInviteJoins() throws Exception {
        configureOldBringsNewTeam();
        when(customerProfiles.findByUserId(USER_ID)).thenReturn(
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 3)),
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 0)),
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 4)));

        CheckLockEntity direct = joiningRequest(TEAM_ID, null);
        CheckLockEntity invite = joiningRequest(null, INVITE_ID);
        Assert.assertFalse(lockOrderLink.apply(direct, new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        Assert.assertFalse(lockOrderLink.apply(invite, new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        assertReject(joiningRequest(null, INVITE_ID), ResponseCodeEnum.E0048);

        verify(customerProfiles, times(3)).findByUserId(USER_ID);
        verify(tradeRepository, times(2)).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());
    }

    @Test
    public void missingOrInvalidProfileRejectsJoiningBeforeReservingStock() {
        configureOldBringsNewTeam();
        when(customerProfiles.findByUserId(USER_ID)).thenReturn(Optional.empty(),
                Optional.of(new CustomerProfile(NOW.plusSeconds(1), 4)));

        assertReject(joiningRequest(TEAM_ID, null), ResponseCodeEnum.E0049);
        assertReject(joiningRequest(TEAM_ID, null), ResponseCodeEnum.E0049);
        verify(tradeRepository, never()).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());
    }

    @Test
    public void mallLockUsesAuthenticatedMallForJoiningAndNeverFallsBackForUnconfiguredMall() throws Exception {
        ActivityOwnerVO ownerA = ActivityOwnerVO.merchant("mall-a", "shop");
        ActivityOwnerVO ownerB = ActivityOwnerVO.merchant("mall-b", "shop");
        ActivityOwnerVO missing = ActivityOwnerVO.merchant("mall-unconfigured", "shop");
        ActivityEntity activity = tradeRepository.getActivityById(ACTIVITY_ID);
        GroupBuyTeamEntity team = buildTeam(ACTIVITY_ID, TeamStatusEnum.PROGRESS, 600_000);
        team.setEligibilityShopId("frozen-shop");
        for (ActivityOwnerVO owner : new ActivityOwnerVO[]{ownerA, ownerB, missing}) {
            when(tradeRepository.getActivityById(owner, ACTIVITY_ID)).thenReturn(activity);
            when(tradeRepository.getTeamById(owner, TEAM_ID)).thenReturn(team);
        }
        when(customerProfiles.findByMallIdAndUserId("mall-a", USER_ID))
                .thenReturn(Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 3)));
        when(customerProfiles.findByMallIdAndUserId("mall-b", USER_ID))
                .thenReturn(Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 4)));

        CheckLockEntity joining = joiningRequest(TEAM_ID, null);
        joining.setOwner(ownerA);
        Assert.assertFalse(lockOrderLink.apply(joining, new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        joining.setOwner(ownerB);
        assertReject(joining, ResponseCodeEnum.E0048);
        joining.setOwner(missing);
        assertReject(joining, ResponseCodeEnum.E0049);

        verify(customerProfiles, never()).findByUserId(USER_ID);
        verify(tradeRepository, times(1)).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());
    }

    @Test
    public void newGroupKeepsExactlyTheRuleReadBeforeItsProfileLookup() throws Exception {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "shop");
        ActivityEntity activity = tradeRepository.getActivityById(ACTIVITY_ID);
        when(tradeRepository.getActivityById(owner, ACTIVITY_ID)).thenReturn(activity);
        var currentRule = new java.util.concurrent.atomic.AtomicReference<>(new CustomerRuleVO(7, 3));
        when(customerRules.findByMallId("mall-a")).thenAnswer(request -> Optional.of(currentRule.get()));
        when(customerProfiles.findByMallIdAndUserId("mall-a", USER_ID)).thenAnswer(request -> {
            currentRule.set(new CustomerRuleVO(14, 3));
            return Optional.of(new CustomerProfile(NOW.minus(10, ChronoUnit.DAYS), 3));
        });
        CheckLockEntity opening = buildCheckLock(null, null);
        opening.setOwner(owner);
        opening.setEligibilityShopId("shop");

        CheckLockResEntity result = lockOrderLink.apply(opening, new LockOrderLinkFactory.DynamicContext());
        Assert.assertEquals(new CustomerRuleVO(7, 3), result.getOpeningCustomerRule());
        assertReject(opening, ResponseCodeEnum.E0047);
        verify(customerRules, times(2)).findByMallId("mall-a");
    }

    @Test
    public void newGroupUsesActivityRuleBeforeLegacyMallRule() throws Exception {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "shop");
        ActivityEntity activity = tradeRepository.getActivityById(ACTIVITY_ID);
        when(tradeRepository.getActivityById(owner, ACTIVITY_ID)).thenReturn(activity);
        when(customerProfiles.findByMallIdAndUserId("mall-a", USER_ID))
                .thenReturn(Optional.of(new CustomerProfile(NOW.minus(5, ChronoUnit.DAYS), 0)));
        CheckLockEntity opening = buildCheckLock(null, null);
        opening.setOwner(owner);
        opening.setEligibilityShopId("shop");
        opening.setActivityCustomerRule(new CustomerRuleVO(3, 0));

        CheckLockResEntity result = lockOrderLink.apply(opening, new LockOrderLinkFactory.DynamicContext());

        Assert.assertEquals(new CustomerRuleVO(3, 0), result.getOpeningCustomerRule());
        verifyNoInteractions(customerRules);
    }

    @Test
    public void existingRuleDecidesTeamIdAndInviteJoinsUsingLiveProfile() throws Exception {
        GroupBuyTeamEntity team = buildTeam(ACTIVITY_ID, TeamStatusEnum.PROGRESS, 600_000);
        team.setEligibilityShopId("historical-shop");
        team.setCustomerRule(new CustomerRuleVO(14, 0));
        when(tradeRepository.getTeamById(TEAM_ID)).thenReturn(team);
        when(customerProfiles.findByUserId(USER_ID)).thenReturn(
                Optional.of(new CustomerProfile(NOW.minus(10, ChronoUnit.DAYS), 0)),
                Optional.of(new CustomerProfile(NOW.minus(10, ChronoUnit.DAYS), 0)),
                Optional.of(new CustomerProfile(NOW.minus(10, ChronoUnit.DAYS), 1)));

        Assert.assertFalse(lockOrderLink.apply(joiningRequest(TEAM_ID, null),
                new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        Assert.assertFalse(lockOrderLink.apply(joiningRequest(null, INVITE_ID),
                new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        assertReject(joiningRequest(null, INVITE_ID), ResponseCodeEnum.E0048);
        verifyNoInteractions(customerRules);
    }

    @Test
    public void inviteChecksAudienceAndCustomerInOneQueryBeforeOccupyingStock() throws Exception {
        configureOldBringsNewTeam();
        tradeRepository.getActivityById(ACTIVITY_ID).setRequiredAudienceTagId("gold-member");
        when(customerProfiles.findByUserId(USER_ID)).thenReturn(
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 0L, Set.of())),
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 0L)),
                Optional.of(new CustomerProfile(RECENTLY_REGISTERED, 0L, Set.of("gold-member"))));

        assertReject(joiningRequest(null, INVITE_ID), ResponseCodeEnum.E0058);
        assertReject(joiningRequest(null, INVITE_ID), ResponseCodeEnum.E0059);
        verify(tradeRepository, never()).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());

        Assert.assertFalse(lockOrderLink.apply(joiningRequest(null, INVITE_ID),
                new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        verify(customerProfiles, times(3)).findByUserId(USER_ID);
    }

    @Test
    public void inviteJoinUsesTheSameProfileForAnyAndAllBeforeReservingStock() throws Exception {
        configureOldBringsNewTeam();
        ActivityEntity activity = tradeRepository.getActivityById(ACTIVITY_ID);
        activity.setRequiredAudienceTagIds(List.of("gold-member", "new-member"));
        var partialMatch = new CustomerProfile(RECENTLY_REGISTERED, 0L, Set.of("gold-member"));
        var fullMatch = new CustomerProfile(RECENTLY_REGISTERED, 0L, Set.of("gold-member", "new-member", "another"));
        when(customerProfiles.findByUserId(USER_ID)).thenReturn(
                Optional.of(partialMatch), Optional.of(fullMatch), Optional.of(partialMatch));

        activity.setAudienceTagMatchMode("ALL");
        assertReject(joiningRequest(null, INVITE_ID), ResponseCodeEnum.E0058);
        verify(tradeRepository, never()).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());
        Assert.assertFalse(lockOrderLink.apply(joiningRequest(null, INVITE_ID),
                new LockOrderLinkFactory.DynamicContext()).getIsHeader());

        activity.setAudienceTagMatchMode("ANY");
        Assert.assertFalse(lockOrderLink.apply(joiningRequest(null, INVITE_ID),
                new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        verify(customerProfiles, times(3)).findByUserId(USER_ID);
        verify(tradeRepository, times(2)).occupyTeamStock(anyInt(), anyInt(), anyString(), anyString());
    }

    @Test
    public void emptyAudienceRuleSkipsProfileLookup() throws Exception {
        ActivityEntity activity = tradeRepository.getActivityById(ACTIVITY_ID);
        activity.setRequiredAudienceTagId("legacy-label");
        activity.setRequiredAudienceTagIds(List.of());
        activity.setAudienceTagMatchMode("ALL");

        Assert.assertTrue(lockOrderLink.apply(buildCheckLock(null, null),
                new LockOrderLinkFactory.DynamicContext()).getIsHeader());
        verifyNoInteractions(customerProfiles);
    }

    private void configureOldBringsNewTeam() {
        GroupBuyTeamEntity team = buildTeam(ACTIVITY_ID, TeamStatusEnum.PROGRESS, 600_000);
        team.setEligibilityShopId("shop-snapshot");
        when(tradeRepository.getTeamById(TEAM_ID)).thenReturn(team);
        when(tradeRepository.checkUserTakeTeamCount(TEAM_ID, USER_ID)).thenReturn(0);
    }

    private CheckLockEntity joiningRequest(String teamId, String inviteId) {
        CheckLockEntity request = buildCheckLock(teamId, inviteId);
        request.setOutTradeNo("current-order");
        return request;
    }

    private void assertReject(CheckLockEntity checkLockEntity, ResponseCodeEnum expected) {
        try {
            lockOrderLink.apply(checkLockEntity, new LockOrderLinkFactory.DynamicContext());
            Assert.fail("应抛出 " + expected.getCode());
        } catch (AppException e) {
            Assert.assertEquals(expected.getCode(), e.getCode());
        } catch (Exception e) {
            Assert.fail("应抛出 AppException，实际：" + e);
        }
    }

    private CheckLockEntity buildCheckLock(String teamId, String inviteId) {
        return CheckLockEntity.builder()
                .activityId(ACTIVITY_ID)
                .goodsId(GOODS_ID)
                .userId(USER_ID)
                .teamId(teamId)
                .inviteId(inviteId)
                .build();
    }

    private GroupBuyTeamEntity buildTeam(Long activityId, TeamStatusEnum teamStatusEnum, long endOffsetMillis) {
        return GroupBuyTeamEntity.builder()
                .teamId(TEAM_ID)
                .activityId(activityId)
                .goodsId(GOODS_ID)
                .teamStatusEnum(teamStatusEnum)
                .targetCount(3)
                .startTime(new Date(System.currentTimeMillis() - 600_000))
                .endTime(new Date(System.currentTimeMillis() + endOffsetMillis))
                .build();
    }

}
