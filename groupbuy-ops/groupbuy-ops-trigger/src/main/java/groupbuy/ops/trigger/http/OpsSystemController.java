package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.OpsSystemDTO.AssignRolesRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.AuditResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.CreateUserRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.PermissionNode;
import groupbuy.ops.api.dto.OpsSystemDTO.ResetPasswordRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.RoleResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.SetEnabledRequest;
import groupbuy.ops.api.dto.OpsSystemDTO.UserResponse;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.system.OpsSystemApi;
import groupbuy.ops.cases.system.IOpsSystemCase;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 执行系统管理 HTTP 契约并转换输出。 */
@RestController
public class OpsSystemController implements OpsSystemApi {

    @Resource
    private IOpsSystemCase system;

    @Override
    public Response<List<UserResponse>> users(long afterId, int limit) {
        var users = system.users(OpsSessionInterceptor.requireIdentity(), afterId, limit);
        return Response.success(users.stream().map(OpsDtoAssembler::user).toList());
    }

    @Override
    public Response<UserResponse> create(CreateUserRequest request) {
        var user = system.create(OpsSessionInterceptor.requireIdentity(), request.username(),
                request.displayName(), request.password(), OpsDtoAssembler.parseRoles(request.roles()));
        return Response.success(OpsDtoAssembler.user(user));
    }

    @Override
    public Response<Void> setEnabled(long userId, SetEnabledRequest request) {
        system.setEnabled(OpsSessionInterceptor.requireIdentity(), userId, request.enabled());
        return Response.success(null);
    }

    @Override
    public Response<Void> resetPassword(long userId, ResetPasswordRequest request) {
        system.resetPassword(OpsSessionInterceptor.requireIdentity(), userId, request.password());
        return Response.success(null);
    }

    @Override
    public Response<Void> assignRoles(long userId, AssignRolesRequest request) {
        system.assignRoles(OpsSessionInterceptor.requireIdentity(), userId, OpsDtoAssembler.parseRoles(request.roles()));
        return Response.success(null);
    }

    @Override
    public Response<List<RoleResponse>> roles() {
        var roles = system.roles(OpsSessionInterceptor.requireIdentity());
        return Response.success(roles.stream().map(OpsDtoAssembler::role).toList());
    }

    @Override
    public Response<List<PermissionNode>> permissions() {
        var permissions = system.permissions(OpsSessionInterceptor.requireIdentity());
        return Response.success(OpsDtoAssembler.permissionTree(permissions));
    }

    @Override
    public Response<List<AuditResponse>> auditLogs(long afterId, int limit) {
        var entries = system.auditLogs(OpsSessionInterceptor.requireIdentity(), afterId, limit);
        return Response.success(entries.stream().map(OpsDtoAssembler::audit).toList());
    }
}
