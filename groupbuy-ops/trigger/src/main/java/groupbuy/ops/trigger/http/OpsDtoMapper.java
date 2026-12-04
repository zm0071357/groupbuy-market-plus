package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.OpsAuthDTO.CurrentUserResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.AuditResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.PermissionNode;
import groupbuy.ops.api.dto.OpsSystemDTO.RoleResponse;
import groupbuy.ops.api.dto.OpsSystemDTO.UserResponse;
import groupbuy.ops.domain.system.AuditEntry;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.PermissionKind;
import groupbuy.ops.domain.system.RoleCode;
import groupbuy.ops.domain.system.SessionIdentity;
import groupbuy.ops.domain.system.UserSummary;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 将 HTTP 输入和输出显式转换为运营领域使用的类型。 */
final class OpsDtoMapper {

    private OpsDtoMapper() {
    }

    static CurrentUserResponse currentUser(SessionIdentity user) {
        List<PermissionGrant> menus = user.permissions().stream()
                .filter(permission -> permission.kind() != PermissionKind.ACTION)
                .toList();
        return new CurrentUserResponse(user.id(), user.username(), user.displayName(), roleCodes(user.roles()),
                user.permissions().stream().map(PermissionGrant::code).sorted().toList(), permissionTree(menus));
    }

    static UserResponse user(UserSummary user) {
        return new UserResponse(user.id(), user.username(), user.displayName(), user.enabled(), roleCodes(user.roles()));
    }

    static AuditResponse audit(AuditEntry entry) {
        return new AuditResponse(entry.id(), entry.actorId(), entry.action(), entry.target(), entry.outcome(), entry.createdAt());
    }

    static RoleResponse role(RoleCode role) {
        String label = switch (role) {
            case SUPER_ADMIN -> "超级管理员";
            case DEVELOPER -> "开发者";
            case OPERATOR -> "运营";
        };
        return new RoleResponse(role.name(), label);
    }

    static Set<RoleCode> parseRoles(Set<String> codes) {
        Set<RoleCode> roles = EnumSet.noneOf(RoleCode.class);
        for (String code : codes) {
            try {
                roles.add(RoleCode.valueOf(code));
            } catch (IllegalArgumentException exception) {
                throw new OpsException(OpsError.INVALID_PARAMETER);
            }
        }
        return roles;
    }

    static List<PermissionNode> permissionTree(List<PermissionGrant> permissions) {
        Map<String, List<PermissionGrant>> byParent = new HashMap<>();
        for (PermissionGrant permission : permissions) {
            String parentCode = permission.parentCode() == null ? "" : permission.parentCode();
            byParent.computeIfAbsent(parentCode, key -> new ArrayList<>()).add(permission);
        }
        return children(byParent, "");
    }

    private static List<PermissionNode> children(Map<String, List<PermissionGrant>> byParent, String parent) {
        return byParent.getOrDefault(parent, List.of()).stream()
                .sorted(Comparator.comparingInt(PermissionGrant::sortOrder).thenComparing(PermissionGrant::code))
                .map(permission -> new PermissionNode(permission.code(), permission.label(), permission.kind().name(),
                        children(byParent, permission.code())))
                .toList();
    }

    private static List<String> roleCodes(Set<RoleCode> roles) {
        return roles.stream().map(Enum::name).sorted().toList();
    }
}
