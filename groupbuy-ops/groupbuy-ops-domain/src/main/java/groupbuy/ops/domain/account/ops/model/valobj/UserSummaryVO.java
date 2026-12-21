package groupbuy.ops.domain.account.ops.model.valobj;

import java.util.Set;

/** 系统管理查询返回的账号摘要。 */
public record UserSummaryVO(long id, String username, String displayName, boolean enabled, Set<RoleCodeEnum> roles) {
    public UserSummaryVO {
        roles = Set.copyOf(roles);
    }
}
