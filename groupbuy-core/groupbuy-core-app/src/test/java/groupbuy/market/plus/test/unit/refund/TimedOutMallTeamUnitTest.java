package groupbuy.market.plus.test.unit.refund;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.valobj.TimedOutMallTeamVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderServiceImpl;
import groupbuy.market.plus.domain.trade.service.task.MallTradeNotificationService;
import org.junit.Before;
import org.junit.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.*;

/** 验证整团超时由领域用例编排，并在登记通知失败时回滚。 */
public class TimedOutMallTeamUnitTest {

    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "merchant-a");
    private final TradeRepository repository = mock(TradeRepository.class);
    private final MallTradeNotificationService notifications = mock(MallTradeNotificationService.class);
    private final RefundOrderServiceImpl service = new RefundOrderServiceImpl();

    @Before
    public void setUp() {
        ReflectionTestUtils.setField(service, "tradeRepository", repository);
        ReflectionTestUtils.setField(service, "mallTradeNotificationService", notifications);
    }

    @Test
    public void onlyTeamsThatTransitionedProduceAnEventIncludingEmptyRosters() {
        List<String> teamIds = List.of("expired", "settled", "empty");
        when(repository.failExpiredLegacyTeams(teamIds)).thenReturn(2);
        when(repository.findMallTeamsReadyToFail(teamIds)).thenReturn(List.of(team("expired"), team("settled"), team("empty")));
        when(repository.failTimedOutMallTeam(OWNER, "expired")).thenReturn(Optional.of(List.of("order-1", "order-2")));
        when(repository.failTimedOutMallTeam(OWNER, "settled")).thenReturn(Optional.empty());
        when(repository.failTimedOutMallTeam(OWNER, "empty")).thenReturn(Optional.of(List.of()));

        assertEquals(Integer.valueOf(4), service.teamTimeoutFail(teamIds));

        verify(notifications).enqueueTeamTimeout(OWNER, 1L, "expired", List.of("order-1", "order-2"), target());
        verify(notifications).enqueueTeamTimeout(OWNER, 1L, "empty", List.of(), target());
        verifyNoMoreInteractions(notifications);
    }

    @Test
    public void enqueueFailureRollsBackTheDomainUseCaseTransaction() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        var status = new SimpleTransactionStatus();
        when(manager.getTransaction(any())).thenReturn(status);
        ProxyFactory factory = new ProxyFactory(service);
        factory.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        RefundOrderService transactionalService = (RefundOrderService) factory.getProxy();
        List<String> teamIds = List.of("expired");
        when(repository.findMallTeamsReadyToFail(teamIds)).thenReturn(List.of(team("expired")));
        when(repository.failTimedOutMallTeam(OWNER, "expired")).thenReturn(Optional.of(List.of("order-1")));
        doThrow(IllegalStateException.class).when(notifications)
                .enqueueTeamTimeout(OWNER, 1L, "expired", List.of("order-1"), target());

        assertThrows(IllegalStateException.class, () -> transactionalService.teamTimeoutFail(teamIds));

        var transaction = inOrder(manager, repository, notifications);
        transaction.verify(manager).getTransaction(argThat(definition -> definition.getTimeout() == 500));
        transaction.verify(repository).failTimedOutMallTeam(OWNER, "expired");
        transaction.verify(notifications).enqueueTeamTimeout(OWNER, 1L, "expired", List.of("order-1"), target());
        transaction.verify(manager).rollback(status);
        verify(manager, never()).commit(any());
    }

    private NotifyConfigVO target() {
        return NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.MQ)
                .notifyExchange("mall.trade").notifyMQ("mall-a.result").build();
    }

    private TimedOutMallTeamVO team(String teamId) {
        return new TimedOutMallTeamVO(OWNER, 1L, teamId, target());
    }
}
