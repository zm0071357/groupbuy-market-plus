package groupbuy.ops.domain.system.model.valobj;

import java.util.Set;

/** 系统管理查询返回的账号摘要。 */
public record UserSummary(long id, String username, String displayName, boolean enabled, Set<RoleCode> roles) {
    public UserSummary {
        roles = Set.copyOf(roles);
    }
}
