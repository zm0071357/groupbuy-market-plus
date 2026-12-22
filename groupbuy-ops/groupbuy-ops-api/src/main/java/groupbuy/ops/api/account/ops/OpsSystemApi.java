package groupbuy.ops.api.account.ops;

import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.AssignRolesRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.AuditResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.CreateUserRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.PermissionNodeResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.ResetPasswordRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.RoleResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.SetEnabledRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.UserResponseDTO;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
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
    Response<List<UserResponseDTO>> users(
            @PositiveOrZero @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @Min(1) @Max(100) @RequestParam(value = "limit", defaultValue = "20") int limit);

    /** 创建运营账号并赋予指定角色。 */
    @PostMapping("/users")
    Response<UserResponseDTO> create(
            @Valid @RequestBody CreateUserRequestDTO request);

    /** 启用或停用指定运营账号。 */
    @PutMapping("/users/{userId}/enabled")
    Response<Void> setEnabled(
            @Positive @PathVariable("userId") long userId, @Valid @RequestBody SetEnabledRequestDTO request);

    /** 由有权限的操作员重置指定账号的密码。 */
    @PutMapping("/users/{userId}/password")
    Response<Void> resetPassword(
            @Positive @PathVariable("userId") long userId, @Valid @RequestBody ResetPasswordRequestDTO request);

    /** 为指定账号重新分配角色。 */
    @PutMapping("/users/{userId}/roles")
    Response<Void> assignRoles(
            @Positive @PathVariable("userId") long userId, @Valid @RequestBody AssignRolesRequestDTO request);

    /** 查询可分配的预置角色。 */
    @GetMapping("/roles")
    Response<List<RoleResponseDTO>> roles();

    /** 查询目录、菜单和操作节点组成的权限树。 */
    @GetMapping("/permissions")
    Response<List<PermissionNodeResponseDTO>> permissions();

    /** 按记录 ID 游标正序查询安全操作审计。 */
    @GetMapping("/audit-logs")
    Response<List<AuditResponseDTO>> auditLogs(
            @PositiveOrZero @RequestParam(value = "afterId", defaultValue = "0") long afterId,
            @Min(1) @Max(100) @RequestParam(value = "limit", defaultValue = "20") int limit);
}
