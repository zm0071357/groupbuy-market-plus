package groupbuy.ops.domain.account.ops.model.valobj;

import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;

import java.util.List;
import java.util.Set;

/** 当前会话可使用的角色和权限快照。 */
public record SessionIdentityVO(long id, String username, String displayName, long authVersion,
                              Set<RoleCodeEnum> roles, List<PermissionGrantVO> permissions) {
    public SessionIdentityVO {
        roles = Set.copyOf(roles);
        permissions = List.copyOf(permissions);
    }

    /** 按当前身份的权限快照校验指定操作。 */
    public void requirePermission(String code) {
        if (permissions.stream().noneMatch(permission -> code.equals(permission.code()))) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
    }
}
