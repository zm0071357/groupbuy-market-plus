package groupbuy.market.plus.test.unit.refund;

import groupbuy.market.plus.cases.trade.TeamTimeoutCaseService;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.entity.PreRefundEntity;
import groupbuy.market.plus.domain.trade.model.valobj.TimeoutOrderVO;
import groupbuy.market.plus.domain.trade.model.valobj.TimeoutTeamVO;
import groupbuy.market.plus.domain.trade.service.invite.InviteService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.io.InputStream;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.mockito.Mockito.*;

/**
 * 超时组队标记失败单元测试
 */
@RunWith(MockitoJUnitRunner.class)
public class TeamTimeoutFailUnitTest {

    @Mock
    private TradeRepository tradeRepository;

    @Mock
    private RefundOrderService refundOrderService;

    @Mock
    private InviteService inviteService;

    @InjectMocks
    private TeamTimeoutCaseService teamTimeoutCaseService;

    @Test
    public void processesTeamAndOrderPagesInOrder() throws Exception {
        Date cutoff = new Date(2000L);
        TimeoutTeamVO firstTeam = new TimeoutTeamVO(1L, "team-1", new Date(1000L));
        TimeoutTeamVO nextTeam = new TimeoutTeamVO(2L, "team-2", firstTeam.deadline());
        List<String> firstTeamIds = List.of(firstTeam.teamId());
        List<String> nextTeamIds = List.of(nextTeam.teamId());
        PreRefundEntity firstOrder = PreRefundEntity.builder().orderId("order-1").build();
        PreRefundEntity nextOrder = PreRefundEntity.builder().orderId("order-2").build();
        when(tradeRepository.getTimeoutScanCutoff()).thenReturn(cutoff);
        when(tradeRepository.getTimeoutTeamPage(eq(cutoff), isNull(), anyInt())).thenReturn(List.of(firstTeam));
        when(tradeRepository.getTimeoutTeamPage(eq(cutoff), eq(firstTeam), anyInt())).thenReturn(List.of(nextTeam));
        when(tradeRepository.getTimeoutOrderPage(eq(firstTeamIds), eq(0L), anyInt()))
                .thenReturn(List.of(new TimeoutOrderVO(11L, firstOrder)));
        when(tradeRepository.getTimeoutOrderPage(eq(firstTeamIds), eq(11L), anyInt()))
                .thenReturn(List.of(new TimeoutOrderVO(12L, nextOrder)));
        when(refundOrderService.teamTimeoutRefund(anyList())).thenReturn(Map.of("successCount", 1));

        teamTimeoutCaseService.processTimeoutTeams(() -> true);

        InOrder inOrder = inOrder(tradeRepository, refundOrderService, inviteService);
        inOrder.verify(tradeRepository).openExpiredPaymentWindows(eq(cutoff), anyInt());
        inOrder.verify(refundOrderService).tryVirtualCompletion(firstTeamIds);
        inOrder.verify(refundOrderService).teamTimeoutRefund(List.of(firstOrder));
        inOrder.verify(refundOrderService).teamTimeoutRefund(List.of(nextOrder));
        inOrder.verify(inviteService).inviteExpire(firstTeamIds);
        inOrder.verify(refundOrderService).teamTimeoutFail(firstTeamIds);
        inOrder.verify(refundOrderService).tryVirtualCompletion(nextTeamIds);
        inOrder.verify(inviteService).inviteExpire(nextTeamIds);
        inOrder.verify(refundOrderService).teamTimeoutFail(nextTeamIds);
    }

    @Test
    public void inviteExpireFailureKeepsTeamFromBeingMarkedFailed() {
        Date cutoff = new Date(2000L);
        List<String> teamIds = List.of("team-1");
        when(tradeRepository.getTimeoutScanCutoff()).thenReturn(cutoff);
        when(tradeRepository.getTimeoutTeamPage(eq(cutoff), isNull(), anyInt()))
                .thenReturn(List.of(new TimeoutTeamVO(1L, "team-1", new Date(1000L))));
        IllegalStateException inviteFailure = new IllegalStateException("处理邀请码失败");
        doThrow(inviteFailure).when(inviteService).inviteExpire(teamIds);

        IllegalStateException actualFailure = Assert.assertThrows(IllegalStateException.class,
                () -> teamTimeoutCaseService.processTimeoutTeams(() -> true));

        Assert.assertSame(inviteFailure, actualFailure);
        verify(refundOrderService, never()).teamTimeoutFail(anyList());
    }

    @Test
    public void losingLockWhileReadingPagePreventsWrites() {
        Date cutoff = new Date(2000L);
        AtomicBoolean hasLock = new AtomicBoolean(true);
        when(tradeRepository.getTimeoutScanCutoff()).thenReturn(cutoff);
        when(tradeRepository.getTimeoutTeamPage(eq(cutoff), isNull(), anyInt())).thenAnswer(invocation -> {
            hasLock.set(false);
            return List.of(new TimeoutTeamVO(1L, "team-1", new Date(1000L)));
        });

        Assert.assertThrows(IllegalStateException.class, () -> teamTimeoutCaseService.processTimeoutTeams(hasLock::get));

        verifyNoInteractions(inviteService, refundOrderService);
    }

    /**
     * 只有超时、拼单中且已无未退单订单的组队才会被标记为失败
     */
    @Test
    public void test_sql_onlyAllRefunded() throws Exception {
        Configuration configuration = new Configuration();
        String resource = "mybatis/mapper/group_buy_team_mapper.xml";
        try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream(resource)) {
            new XMLMapperBuilder(inputStream, configuration, resource, configuration.getSqlFragments()).parse();
        }
        String sql = configuration.getMappedStatement("groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao.updateTimeoutTeamFail")
                .getBoundSql(Map.of("timeoutTeamIdList", List.of("team-1"))).getSql().replaceAll("\\s+", " ");

        Assert.assertTrue(sql, sql.contains("set t.status = 2"));
        Assert.assertTrue(sql, sql.contains("where t.status = 0 and t.payment_report_deadline <= now(3)"));
        // 仅同归属下仍待支付、已支付的订单会阻塞关闭，历史退单和商城关单均为终态。
        Assert.assertTrue(sql, sql.contains("not exists ( select 1 from group_buy_team_order o where o.team_id = t.team_id and o.status in (0, 1)"));
        Assert.assertTrue(sql, sql.contains("o.mall_id = t.mall_id and o.merchant_id = t.merchant_id"));

        String scoped = configuration.getMappedStatement("groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao.failScopedTimeoutTeam")
                .getBoundSql(null).getSql().replaceAll("\\s+", " ");
        Assert.assertTrue(scoped, scoped.contains("t.team_id = ? and t.mall_id = ? and t.merchant_id = ?"));
        Assert.assertTrue(scoped, scoped.contains("t.status = 0 and t.payment_report_deadline <= now(3) and not exists"));
        Assert.assertTrue(scoped, scoped.contains("o.status in (0, 1)"));
    }

}
