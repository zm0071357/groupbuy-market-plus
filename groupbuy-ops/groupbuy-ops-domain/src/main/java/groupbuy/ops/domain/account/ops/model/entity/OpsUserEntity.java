package groupbuy.ops.domain.account.ops.model.entity;

import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.experimental.Accessors;

import java.util.Set;

/** 运营账号实体。账号身份在启停、重置密码等状态变更中保持稳定。 */
@Getter
@Accessors(fluent = true)
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public final class OpsUserEntity {
    @EqualsAndHashCode.Include
    private final long id;
    private final String username;
    private final String displayName;
    private final String passwordHash;
    private final boolean enabled;
    private final long authVersion;
    private final Set<RoleCodeEnum> roles;

    /** 从已持久化的账号状态构造领域实体。 */
    @Builder
    public OpsUserEntity(long id, String username, String displayName, String passwordHash,
                         boolean enabled, long authVersion, Set<RoleCodeEnum> roles) {
        this.id = id;
        this.username = username;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.enabled = enabled;
        this.authVersion = authVersion;
        this.roles = Set.copyOf(roles);
    }

    /** 变更账号启用状态，重复提交保持原会话版本。 */
    public OpsUserEntity withEnabled(boolean nextEnabled) {
        if (enabled == nextEnabled) {
            return this;
        }
        return new OpsUserEntity(id, username, displayName, passwordHash, nextEnabled, authVersion + 1, roles);
    }

    /** 重置密码摘要并更换会话版本。 */
    public OpsUserEntity withPasswordHash(String newPasswordHash) {
        return new OpsUserEntity(id, username, displayName, newPasswordHash, enabled, authVersion + 1, roles);
    }

    /** 判断签发时的版本是否仍能使用当前账号。 */
    public boolean acceptsSession(long sessionVersion) {
        return enabled && authVersion == sessionVersion;
    }

    @Override
    public String toString() {
        return "OpsUserEntity[id=" + id + ", enabled=" + enabled + ", authVersion=" + authVersion + "]";
    }

    /** 避免构造参数中的密码摘要进入日志。 */
    public static class OpsUserEntityBuilder {
        @Override
        public String toString() {
            return "OpsUserEntityBuilder";
        }
    }
}
