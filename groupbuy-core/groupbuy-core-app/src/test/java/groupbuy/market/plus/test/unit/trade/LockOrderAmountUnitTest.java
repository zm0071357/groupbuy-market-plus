package groupbuy.market.plus.test.unit.trade;

import groupbuy.market.plus.domain.trade.model.aggregate.LockOrderAggregate;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import groupbuy.market.plus.infrastructure.adapter.repository.TradeRepositoryImpl;
import groupbuy.market.plus.infrastructure.id.SnowflakeTeamIdGenerator;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamOrderDao;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeamOrder;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeam;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.dao.DuplicateKeyException;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.math.BigDecimal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class LockOrderAmountUnitTest {

    @Test
    public void persistsAndReturnsTotalDiscountIncludingHeaderDiscount() {
        TradeRepositoryImpl repository = new TradeRepositoryImpl();
        GroupBuyTeamOrderDao orderDao = mock(GroupBuyTeamOrderDao.class);
        ReflectionTestUtils.setField(repository, "groupBuyTeamOrderDao", orderDao);
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", mock(GroupBuyTeamDao.class));
        ReflectionTestUtils.setField(repository, "teamIdGenerator", new SnowflakeTeamIdGenerator(0, Clock.systemUTC()));
        LockOrderEntity result = repository.lockOrder(openingOrder());

        ArgumentCaptor<GroupBuyTeamOrder> saved = ArgumentCaptor.forClass(GroupBuyTeamOrder.class);
        verify(orderDao).insert(saved.capture());
        assertEquals(new BigDecimal("76.00"), result.getPayPrice());
        assertEquals(new BigDecimal("24.00"), result.getDeductionPrice());
        assertEquals(result.getDeductionPrice(), saved.getValue().getDeductionPrice());
    }

    @Test
    public void replayUsesActualAmountsForLegacyOrder() {
        TradeRepositoryImpl repository = new TradeRepositoryImpl();
        GroupBuyTeamOrderDao orderDao = mock(GroupBuyTeamOrderDao.class);
        ReflectionTestUtils.setField(repository, "groupBuyTeamOrderDao", orderDao);
        when(orderDao.getNoPayLockOrderByOutTradeNo(any())).thenReturn(GroupBuyTeamOrder.builder()
                .teamId("TEAM12345678").originalPrice(new BigDecimal("100.00")).payPrice(new BigDecimal("76.00"))
                .deductionPrice(new BigDecimal("20.00")).status(0).build());

        LockOrderEntity result = repository.getNoPayLockOrderByOutTradeNo("user01", "out1");
        assertEquals(new BigDecimal("24.00"), result.getDeductionPrice());
        assertEquals("TEAM12345678", result.getTeamId());
    }

    @Test
    public void retriesOnlyTheCollidingTeamNumberAndUsesTheSavedNumberForTheOrder() {
        TradeRepositoryImpl repository = new TradeRepositoryImpl();
        GroupBuyTeamDao teamDao = mock(GroupBuyTeamDao.class);
        GroupBuyTeamOrderDao orderDao = mock(GroupBuyTeamOrderDao.class);
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", teamDao);
        ReflectionTestUtils.setField(repository, "groupBuyTeamOrderDao", orderDao);
        ReflectionTestUtils.setField(repository, "teamIdGenerator", new SnowflakeTeamIdGenerator(0, Clock.systemUTC()));
        List<String> attempts = new ArrayList<>();
        doAnswer(call -> {
            attempts.add(call.<GroupBuyTeam>getArgument(0).getTeamId());
            if (attempts.size() == 1) {
                throw new DuplicateKeyException("Duplicate entry for key 'group_buy_team.uk_group_buy_team_id'");
            }
            return null;
        }).when(teamDao).insert(any());

        LockOrderEntity result = repository.lockOrder(openingOrder());

        assertEquals(2, attempts.size());
        assertNotEquals(attempts.get(0), attempts.get(1));
        assertEquals(attempts.get(1), result.getTeamId());
        verify(orderDao).insert(argThat(order -> result.getTeamId().equals(order.getTeamId())));
    }

    @Test
    public void doesNotWriteAnOrderWhenTeamNumberRetriesAreExhausted() {
        TradeRepositoryImpl repository = new TradeRepositoryImpl();
        GroupBuyTeamDao teamDao = mock(GroupBuyTeamDao.class);
        GroupBuyTeamOrderDao orderDao = mock(GroupBuyTeamOrderDao.class);
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", teamDao);
        ReflectionTestUtils.setField(repository, "groupBuyTeamOrderDao", orderDao);
        ReflectionTestUtils.setField(repository, "teamIdGenerator", new SnowflakeTeamIdGenerator(0, Clock.systemUTC()));
        doThrow(new DuplicateKeyException("Duplicate entry for key 'uk_group_buy_team_id'")).when(teamDao).insert(any());

        assertEquals("E0031", assertThrows(AppException.class, () -> repository.lockOrder(openingOrder())).getCode());
        verify(teamDao, times(3)).insert(any());
        verifyNoInteractions(orderDao);
    }

    private LockOrderAggregate openingOrder() {
        return LockOrderAggregate.builder()
                .userEntity(UserEntity.builder().userId("user01").build())
                .groupBuyTeamEntity(GroupBuyTeamEntity.builder().activityId(100123L).validTime(15)
                        .notifyConfigVO(NotifyConfigVO.builder().notifyTypeEnum(NotifyTypeEnum.MQ).build()).build())
                .orderDetailEntity(OrderDetailEntity.builder().originalPrice(new BigDecimal("100.00"))
                        .deductionPrice(new BigDecimal("20.00")).payPrice(new BigDecimal("80.00")).build())
                .checkLockResEntity(CheckLockResEntity.builder().isHeader(true).build())
                .build();
    }
}
