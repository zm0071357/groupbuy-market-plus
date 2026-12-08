package groupbuy.ops.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/** 账号、角色、权限和审计的运营后台协议。 */
public final class OpsSystemDTO {

    private OpsSystemDTO() {
    }

    /** 创建内部操作员。密码以字节计的限制由后端校验。 */
    public record CreateUserRequest(@NotBlank @Size(max = 64) String username,
                                    @NotBlank @Size(max = 64) String displayName,
                                    @NotBlank @Size(max = 72) String password,
                                    @NotEmpty @Size(max = 3) Set<@NotBlank @Size(max = 32) String> roles) {
        @Override
        public String toString() {
            return "CreateUserRequest";
        }
    }

    /** 更新账号的启停状态，enabled 为必填字段。 */
    public record SetEnabledRequest(@NotNull Boolean enabled) {
    }

    /** 覆盖操作员的全部角色。 */
    public record AssignRolesRequest(@NotEmpty @Size(max = 3) Set<@NotBlank @Size(max = 32) String> roles) {
    }

    /** 设置操作员的新密码。 */
    public record ResetPasswordRequest(@NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "ResetPasswordRequest";
        }
    }

    /** 操作员管理视图。 */
    public record UserResponse(long id, String username, String displayName, boolean enabled, List<String> roles) {
    }

    /** 内置角色的标识及显示名。 */
    public record RoleResponse(String code, String label) {
    }

    /** 目录、菜单或操作权限，叶节点的 children 为空列表。 */
    public record PermissionNode(String code, String label, String kind, List<PermissionNode> children) {
    }

    /** 审计记录，createdAt 使用 ISO 8601 UTC 时间。 */
    public record AuditResponse(long id, long actorId, String action, String target, String outcome, Instant createdAt) {
    }
}
