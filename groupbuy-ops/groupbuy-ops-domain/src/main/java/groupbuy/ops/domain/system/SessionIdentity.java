package groupbuy.ops.domain.system;

import java.util.List;
import java.util.Set;

/** 当前会话可使用的角色和权限快照。 */
public record SessionIdentity(long id, String username, String displayName, long authVersion,
                              Set<RoleCode> roles, List<PermissionGrant> permissions) {
    public SessionIdentity {
        roles = Set.copyOf(roles);
        permissions = List.copyOf(permissions);
    }
}
