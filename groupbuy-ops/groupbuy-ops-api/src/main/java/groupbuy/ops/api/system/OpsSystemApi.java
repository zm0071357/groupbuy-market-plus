package groupbuy.ops.api.system;

import groupbuy.ops.api.dto.OpsSystemDTO.AssignRolesRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.AuditResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.CreateUserRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.PermissionNode;
import groupbuy.ops.api.dto.OpsSystemDTO.ResetPasswordRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.RoleResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.SetEnabledRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.UserResponse;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** 运营账号、预置角色、权限和安全操作审计的 HTTP 契约，请求通过 Authorization Bearer 提交会话。 */
@RequestMapping(OpsAuthApi.API_BASE + "/system")
public interface OpsSystemApi {

    /** 按用户 ID 游标正序查询账号。 */
    @GetMapping("/users")
    Response<List<UserResponse>> users(
            @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 创建运营账号并赋予指定角色。 */
    @PostMapping("/users")
    Response<UserResponse> create(
            @Valid @RequestBody CreateUserRequest request);

    /** 启用或停用指定运营账号。 */
    @PutMapping("/users/{userId}/enabled")
    Response<Void> setEnabled(
            @PathVariable("userId") long userId, @Valid @RequestBody SetEnabledRequest request);

    /** 由有权限的操作员重置指定账号的密码。 */
    @PutMapping("/users/{userId}/password")
    Response<Void> resetPassword(
            @PathVariable("userId") long userId, @Valid @RequestBody ResetPasswordRequest request);

    /** 为指定账号重新分配角色。 */
    @PutMapping("/users/{userId}/roles")
    Response<Void> assignRoles(
            @PathVariable("userId") long userId, @Valid @RequestBody AssignRolesRequest request);

    /** 查询可分配的预置角色。 */
    @GetMapping("/roles")
    Response<List<RoleResponse>> roles();

    /** 查询目录、菜单和操作节点组成的权限树。 */
    @GetMapping("/permissions")
    Response<List<PermissionNode>> permissions();

    /** 按记录 ID 游标正序查询安全操作审计。 */
    @GetMapping("/audit-logs")
    Response<List<AuditResponse>> auditLogs(
            @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @RequestParam(value = "limit", defaultValue = "20") int limit);
}
