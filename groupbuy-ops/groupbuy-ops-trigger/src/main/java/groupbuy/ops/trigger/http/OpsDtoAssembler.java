package groupbuy.ops.trigger.http;

import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.CurrentUserResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.AuditResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.PermissionNodeResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.RoleResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsSystemDTO.UserResponseDTO;
import groupbuy.ops.domain.account.ops.model.valobj.AuditEntryVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.account.ops.model.valobj.UserSummaryVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 将 HTTP 输入和输出显式转换为运营领域使用的类型。 */
final class OpsDtoAssembler {

    private OpsDtoAssembler() {
    }

    static CurrentUserResponseDTO currentUser(SessionIdentityVO user, String email) {
        List<PermissionGrantVO> menus = user.permissions().stream()
                .filter(permission -> permission.kind() != PermissionKindEnum.ACTION)
                .toList();
        return new CurrentUserResponseDTO(user.id(), user.username(), user.displayName(), roleCodes(user.roles()),
                user.permissions().stream().map(PermissionGrantVO::code).sorted().toList(), permissionTree(menus), email);
    }

    static UserResponseDTO user(UserSummaryVO user) {
        return new UserResponseDTO(user.id(), user.username(), user.displayName(), user.enabled(), roleCodes(user.roles()));
    }

    static AuditResponseDTO audit(AuditEntryVO entry) {
        return new AuditResponseDTO(entry.id(), entry.actorId(), entry.action(), entry.target(), entry.outcome(), entry.createdAt());
    }

    static RoleResponseDTO role(RoleCodeEnum role) {
        return new RoleResponseDTO(role.name(), role.label());
    }

    static Set<RoleCodeEnum> parseRoles(Set<String> codes) {
        Set<RoleCodeEnum> roles = EnumSet.noneOf(RoleCodeEnum.class);
        for (String code : codes) {
            try {
                roles.add(RoleCodeEnum.valueOf(code));
            } catch (IllegalArgumentException exception) {
                throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
            }
        }
        return roles;
    }

    static List<PermissionNodeResponseDTO> permissionTree(List<PermissionGrantVO> permissions) {
        Map<String, List<PermissionGrantVO>> byParent = new HashMap<>();
        for (PermissionGrantVO permission : permissions) {
            String parentCode = permission.parentCode() == null ? "" : permission.parentCode();
            byParent.computeIfAbsent(parentCode, key -> new ArrayList<>()).add(permission);
        }
        return children(byParent, "");
    }

    private static List<PermissionNodeResponseDTO> children(Map<String, List<PermissionGrantVO>> byParent, String parent) {
        return byParent.getOrDefault(parent, List.of()).stream()
                .sorted(Comparator.comparingInt(PermissionGrantVO::sortOrder).thenComparing(PermissionGrantVO::code))
                .map(permission -> new PermissionNodeResponseDTO(permission.code(), permission.label(), permission.kind().name(),
                        children(byParent, permission.code())))
                .toList();
    }

    private static List<String> roleCodes(Set<RoleCodeEnum> roles) {
        return roles.stream().map(Enum::name).sorted().toList();
    }
}
