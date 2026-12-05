package groupbuy.ops.trigger.http;

import cn.dev33.satoken.annotation.SaCheckPermission;
import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.AssignRolesRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.AuditResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.CreateUserRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.PermissionNode;
import groupbuy.ops.api.dto.OpsSystemDTO.ResetPasswordRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.RoleResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.SetEnabledRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.UserResponse;
import groupbuy.ops.domain.system.service.SystemManagementService;
import groupbuy.ops.domain.system.SessionIdentity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/** 系统管理 HTTP 入口，按接口检查操作权限。 */
@RestController
@RequestMapping(OpsWebSecurityConfig.API_BASE + "/system")
public class OpsSystemController {

    private final SystemManagementService service;

    public OpsSystemController(SystemManagementService service) {
        this.service = service;
    }

    /** 按 ID 游标正序查询操作员。 */
    @SaCheckPermission("system:user:list")
    @GetMapping("/users")
    public OpsResponse<List<UserResponse>> users(@RequestParam(defaultValue = "0") long afterId,
                                                 @RequestParam(defaultValue = "20") int limit) {
        return OpsResponse.success(service.listUsers(afterId, limit).stream().map(OpsDtoMapper::user).toList());
    }

    /** 创建内部账号并分配内置角色。 */
    @SaCheckPermission("system:user:create")
    @PostMapping("/users")
    public OpsResponse<UserResponse> create(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                            @Valid @RequestBody CreateUserRequest request) {
        var user = service.createUser(actor.id(), request.username(), request.displayName(),
                request.password(), OpsDtoMapper.parseRoles(request.roles()));
        return OpsResponse.success(OpsDtoMapper.user(user));
    }

    /** 启用或停用操作员账号。 */
    @SaCheckPermission("system:user:enable")
    @PutMapping("/users/{userId}/enabled")
    public OpsResponse<Void> setEnabled(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                        @PathVariable long userId, @Valid @RequestBody SetEnabledRequest request) {
        service.setEnabled(actor.id(), userId, request.enabled());
        return OpsResponse.success(null);
    }

    /** 设置操作员的新密码。 */
    @SaCheckPermission("system:user:reset-password")
    @PutMapping("/users/{userId}/password")
    public OpsResponse<Void> resetPassword(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                           @PathVariable long userId, @Valid @RequestBody ResetPasswordRequest request) {
        service.resetPassword(actor.id(), userId, request.password());
        return OpsResponse.success(null);
    }

    /** 覆盖操作员的角色集合。 */
    @SaCheckPermission("system:user:assign-role")
    @PutMapping("/users/{userId}/roles")
    public OpsResponse<Void> assignRoles(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor,
                                         @PathVariable long userId, @Valid @RequestBody AssignRolesRequest request) {
        service.assignRoles(actor.id(), userId, OpsDtoMapper.parseRoles(request.roles()));
        return OpsResponse.success(null);
    }

    /** 查询可分配的内置角色。 */
    @SaCheckPermission("system:role:list")
    @GetMapping("/roles")
    public OpsResponse<List<RoleResponse>> roles() {
        return OpsResponse.success(service.listRoles().stream().map(OpsDtoMapper::role).toList());
    }

    /** 查询目录、菜单及操作权限组成的完整权限树。 */
    @SaCheckPermission("system:role:list")
    @GetMapping("/permissions")
    public OpsResponse<List<PermissionNode>> permissions(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity actor) {
        return OpsResponse.success(OpsDtoMapper.permissionTree(service.listPermissions(actor.id())));
    }

    /** 按 ID 游标正序查询登录和运营操作审计。 */
    @SaCheckPermission("system:audit:list")
    @GetMapping("/audit-logs")
    public OpsResponse<List<AuditResponse>> auditLogs(@RequestParam(defaultValue = "0") long afterId,
                                                     @RequestParam(defaultValue = "20") int limit) {
        return OpsResponse.success(service.listAudits(afterId, limit).stream().map(OpsDtoMapper::audit).toList());
    }
}
