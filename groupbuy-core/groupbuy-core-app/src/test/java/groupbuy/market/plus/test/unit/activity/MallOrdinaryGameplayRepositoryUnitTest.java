package groupbuy.market.plus.test.unit.activity;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.adapter.repository.ActivityAdminRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.ActivityAdminDao;
import groupbuy.market.plus.infrastructure.dao.po.ManagedActivity;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class MallOrdinaryGameplayRepositoryUnitTest {
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", "shop-a");
    private final ActivityAdminDao dao = mock(ActivityAdminDao.class);
    private final ActivityAdminRepositoryImpl repository = new ActivityAdminRepositoryImpl();

    @Test
    public void directMallDraftCannotBypassMallGameplayChoice() {
        ReflectionTestUtils.setField(repository, "adminDao", dao);
        when(dao.lockMallActivityPlayMask("mall-a")).thenReturn(6);

        assertEquals("E0057", assertThrows(AppException.class, () -> repository.create(OWNER, null)).getCode());
        verify(dao, never()).create(eq(OWNER), any());
    }

    @Test
    public void directMallPublishRechecksCurrentRulesForDrafts() {
        ReflectionTestUtils.setField(repository, "adminDao", dao);
        ManagedActivity row = new ManagedActivity();
        row.setState("DRAFT");
        when(dao.find(OWNER, 71L, true)).thenReturn(row);
        when(dao.lockMallActivityPlayMask("mall-a")).thenReturn(6);

        assertEquals("E0057", assertThrows(AppException.class, () -> repository.publish(OWNER, 71L, null, null)).getCode());
    }

    @Test
    public void directMallReplaysPreviouslyPublishedActivityAfterRuleChanges() {
        ReflectionTestUtils.setField(repository, "adminDao", dao);
        ManagedActivity row = new ManagedActivity();
        row.setState("PUBLISHED");
        row.setActivityId(71L);
        when(dao.find(OWNER, 71L, true)).thenReturn(row);
        when(dao.lockMallActivityPlayMask("mall-a")).thenReturn(0);

        assertEquals(71L, repository.publish(OWNER, 71L, null, null));
    }
}
