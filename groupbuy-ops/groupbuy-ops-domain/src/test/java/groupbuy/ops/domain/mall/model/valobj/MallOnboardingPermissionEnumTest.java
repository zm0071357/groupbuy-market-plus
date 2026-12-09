package groupbuy.ops.domain.mall.model.valobj;

import groupbuy.ops.domain.system.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.system.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.system.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MallOnboardingPermissionEnumTest {

    @Test
    void openingRequiresBothPermissionAndSuperAdministratorRole() {
        assertDenied(MallOnboardingPermissionEnum.OPEN,
                actor(RoleCodeEnum.OPERATOR, "onboarding:application:commission"));
        assertDenied(MallOnboardingPermissionEnum.OPEN,
                actor(RoleCodeEnum.SUPER_ADMIN, "onboarding:application:review"));
        assertDoesNotThrow(() -> MallOnboardingPermissionEnum.OPEN.require(
                actor(RoleCodeEnum.SUPER_ADMIN, "onboarding:application:commission")));
    }

    @Test
    void reviewUsesTheReviewGrantIndependentlyOfReadAccess() {
        assertDenied(MallOnboardingPermissionEnum.REVIEW,
                actor(RoleCodeEnum.OPERATOR, "onboarding:application:list"));
        assertDoesNotThrow(() -> MallOnboardingPermissionEnum.REVIEW.require(
                actor(RoleCodeEnum.OPERATOR, "onboarding:application:review")));
    }

    private static void assertDenied(MallOnboardingPermissionEnum permission, SessionIdentityVO actor) {
        OpsException error = assertThrows(OpsException.class, () -> permission.require(actor));
        assertEquals(OpsErrorCodeEnum.FORBIDDEN, error.getError());
    }

    private static SessionIdentityVO actor(RoleCodeEnum role, String permission) {
        return new SessionIdentityVO(1L, "operator", "运营人员", 0L, Set.of(role),
                List.of(new PermissionGrantVO(permission, null, "入驻操作", PermissionKindEnum.ACTION, 0)));
    }
}
