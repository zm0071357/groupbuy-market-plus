package groupbuy.market.plus.test.unit.activity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.adapter.repository.ActivityAdminRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.ActivityAdminDao;
import groupbuy.market.plus.infrastructure.dao.GroupBuyTeamDao;
import groupbuy.market.plus.infrastructure.dao.po.ManagedActivity;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 验证手动下架时组队停止售卖，并使用当前 DCC 值固定支付补报窗口。 */
public class ActivitySaleClosureUnitTest {

    @Test
    public void activityClosureStopsTeamSalesBeforePublishingOfflineState() {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-test", "shop-test");
        ActivityAdminDao activities = mock(ActivityAdminDao.class);
        GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
        ActivityAdminRepositoryImpl repository = new ActivityAdminRepositoryImpl();
        ReflectionTestUtils.setField(repository, "adminDao", activities);
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", teams);
        ManagedActivity row = new ManagedActivity();
        row.setActivityId(12L);
        row.setState("PUBLISHED");
        when(activities.find(owner, 12L, true)).thenReturn(row);
        when(activities.stopManagedOpening(owner, 12L)).thenReturn(1);
        when(activities.changeState(owner, row)).thenReturn(1);

        assertTrue(repository.offline(owner, 12L));
        var order = inOrder(activities, teams);
        order.verify(activities).stopManagedOpening(owner, 12L);
        order.verify(teams).stopActivityTeamSales(owner, 12L);
        order.verify(activities).changeState(owner, row);

        assertTrue(repository.offline(owner, 12L));
        verify(teams, times(1)).stopActivityTeamSales(owner, 12L);
    }

    @Test
    public void platformTakedownStillBlocksVirtualCompletionForPreviouslyStoppedTeams() {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-test", "shop-test");
        ActivityAdminDao activities = mock(ActivityAdminDao.class);
        GroupBuyTeamDao teams = mock(GroupBuyTeamDao.class);
        ActivityAdminRepositoryImpl repository = new ActivityAdminRepositoryImpl();
        ReflectionTestUtils.setField(repository, "adminDao", activities);
        ReflectionTestUtils.setField(repository, "groupBuyTeamDao", teams);
        ManagedActivity row = new ManagedActivity();
        row.setActivityId(12L);
        row.setState("OFFLINE");
        when(activities.find(owner, 12L, true)).thenReturn(row);

        assertTrue(repository.offline(owner, 12L, true));
        verify(teams).blockActivityVirtualCompletion(owner, 12L);
        verify(teams, never()).stopActivityTeamSales(owner, 12L);
    }
}
