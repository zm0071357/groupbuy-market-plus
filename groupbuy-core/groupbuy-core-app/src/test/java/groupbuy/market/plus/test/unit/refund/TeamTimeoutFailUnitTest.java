package groupbuy.market.plus.test.unit.refund;

import groupbuy.market.plus.cases.trade.TeamTimeoutCaseService;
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
import java.util.Collections;

import static org.mockito.Mockito.*;

/**
 * 超时组队标记失败单元测试
 */
@RunWith(MockitoJUnitRunner.class)
public class TeamTimeoutFailUnitTest {

    @Mock
    private RefundOrderService refundOrderService;

    @Mock
    private InviteService inviteService;

    @InjectMocks
    private TeamTimeoutCaseService teamTimeoutCaseService;

    /**
     * 执行顺序：超时退单 → 邀请码失效 → 标记组队失败
     */
    @Test
    public void test_case_order() throws Exception {
        when(refundOrderService.teamTimeoutRefund()).thenReturn(Collections.emptyMap());
        when(refundOrderService.teamTimeoutFail()).thenReturn(1);

        teamTimeoutCaseService.processTimeoutTeams();

        InOrder inOrder = inOrder(refundOrderService, inviteService);
        inOrder.verify(refundOrderService).teamTimeoutRefund();
        inOrder.verify(inviteService).inviteExpire();
        inOrder.verify(refundOrderService).teamTimeoutFail();
    }

    @Test
    public void test_inviteExpireFailure_keepsTeamFromBeingMarkedFailed() throws Exception {
        IllegalStateException inviteFailure = new IllegalStateException("处理邀请码失败");
        doThrow(inviteFailure).when(inviteService).inviteExpire();

        IllegalStateException actualFailure = Assert.assertThrows(IllegalStateException.class,
                teamTimeoutCaseService::processTimeoutTeams);

        Assert.assertSame(inviteFailure, actualFailure);
        verify(refundOrderService).teamTimeoutRefund();
        verify(refundOrderService, never()).teamTimeoutFail();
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
                .getBoundSql(null).getSql().replaceAll("\\s+", " ");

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
