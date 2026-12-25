package groupbuy.ops.trigger.http;

import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.AssignRolesRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.AuditResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.CreateUserRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.PermissionNodeResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.ResetPasswordRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.RoleResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.SetEnabledRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.UserResponseDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.account.ops.OpsSystemApi;
import groupbuy.ops.cases.account.ops.IOpsSystemCaseService;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 执行系统管理 HTTP 契约并转换输出。 */
@RestController
public class OpsSystemController implements OpsSystemApi {

    @Resource
    private IOpsSystemCaseService system;

    @Override
    public Response<List<UserResponseDTO>> users(long afterId, int limit) {
        var users = system.users(OpsSessionInterceptor.requireIdentity(), afterId, limit);
        return Response.success(users.stream().map(OpsDtoAssembler::user).toList());
    }

    @Override
    public Response<UserResponseDTO> create(CreateUserRequestDTO request) {
        var user = system.create(OpsSessionInterceptor.requireIdentity(), request.username(),
                request.displayName(), request.password(), OpsDtoAssembler.parseRoles(request.roles()));
        return Response.success(OpsDtoAssembler.user(user));
    }

    @Override
    public Response<Void> setEnabled(long userId, SetEnabledRequestDTO request) {
        system.setEnabled(OpsSessionInterceptor.requireIdentity(), userId, request.enabled());
        return Response.success(null);
    }

    @Override
    public Response<Void> resetPassword(long userId, ResetPasswordRequestDTO request) {
        system.resetPassword(OpsSessionInterceptor.requireIdentity(), userId, request.password());
        return Response.success(null);
    }

    @Override
    public Response<Void> assignRoles(long userId, AssignRolesRequestDTO request) {
        system.assignRoles(OpsSessionInterceptor.requireIdentity(), userId, OpsDtoAssembler.parseRoles(request.roles()));
        return Response.success(null);
    }

    @Override
    public Response<List<RoleResponseDTO>> roles() {
        var roles = system.roles(OpsSessionInterceptor.requireIdentity());
        return Response.success(roles.stream().map(OpsDtoAssembler::role).toList());
    }

    @Override
    public Response<List<PermissionNodeResponseDTO>> permissions() {
        var permissions = system.permissions(OpsSessionInterceptor.requireIdentity());
        return Response.success(OpsDtoAssembler.permissionTree(permissions));
    }

    @Override
    public Response<List<AuditResponseDTO>> auditLogs(long afterId, int limit) {
        var entries = system.auditLogs(OpsSessionInterceptor.requireIdentity(), afterId, limit);
        return Response.success(entries.stream().map(OpsDtoAssembler::audit).toList());
    }
}
