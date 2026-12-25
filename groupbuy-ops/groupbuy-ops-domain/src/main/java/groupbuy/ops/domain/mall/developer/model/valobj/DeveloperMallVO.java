package groupbuy.ops.domain.mall.developer.model.valobj;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

import java.util.Set;

/** 开发者工作区的商城及成员业务视图。 */
public final class DeveloperMallVO {
    private DeveloperMallVO() {
    }

    public record Mall(String mallId, String mallName, long ownerAccountId) {
        public void requireOwner(long accountId) {
            if (ownerAccountId != accountId) {
                throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
            }
        }
    }

    public record Access(long id, String mallId, String mallName, boolean owner,
                         Set<DeveloperMallPermissionEnum> permissions) {
    }

    public record Member(long id, long accountId, String displayName, boolean owner,
                         Set<DeveloperMallPermissionEnum> permissions) {
        public void require(DeveloperMallPermissionEnum permission) {
            if (!owner && !permissions.contains(permission)) {
                throw new MerchantException(MerchantErrorCodeEnum.FORBIDDEN);
            }
        }
    }
}
