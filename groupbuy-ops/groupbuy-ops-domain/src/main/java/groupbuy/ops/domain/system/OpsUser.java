package groupbuy.ops.domain.system;

import java.util.Set;

/** 运营账号的持久化快照。密码只记录摘要，authVersion 在授权相关操作后递增。 */
public record OpsUser(long id, String username, String displayName, String passwordHash,
                      boolean enabled, long authVersion, Set<RoleCode> roles) {
    public OpsUser {
        roles = Set.copyOf(roles);
    }

    @Override
    public String toString() {
        return "OpsUser[id=" + id + ", enabled=" + enabled + ", authVersion=" + authVersion + "]";
    }
}
