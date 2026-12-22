package groupbuy.ops.api.account.ops.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 操作员认证及授权信息的 HTTP 协议。 */
public final class OpsAuthDTO {

    private OpsAuthDTO() {
    }

    /** 账号和密码，密码仅在认证请求中使用。 */
    public record LoginRequestDTO(@NotBlank @Size(max = 64) String username,
                                  @NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "LoginRequestDTO";
        }
    }

    /** 仅登录成功时返回会话令牌，后续通过 Authorization Bearer 传入。 */
    public record LoginResponseDTO(String token, CurrentUserResponseDTO user) {
        @Override
        public String toString() {
            return "LoginResponseDTO";
        }
    }

    /** 当前操作员身份、角色、权限码和可访问菜单。尚未绑定验证邮箱时，email 为空。 */
    public record CurrentUserResponseDTO(long id, String username, String displayName, List<String> roles,
                                         List<String> permissionCodes,
                                         List<OpsSystemDTO.PermissionNodeResponseDTO> menus, String email) {
    }
}
