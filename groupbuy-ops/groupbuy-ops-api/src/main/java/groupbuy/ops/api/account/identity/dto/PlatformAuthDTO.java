package groupbuy.ops.api.account.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 统一登录和操作员邮箱绑定的 HTTP 数据契约。 */
public final class PlatformAuthDTO {

    private PlatformAuthDTO() {
    }

    /** 收取验证码的邮箱。 */
    public record EmailRequestDTO(@NotBlank @Size(max = 320) String email) {
    }

    /** 用于当前操作的 6 位邮箱验证码。 */
    public record EmailCodeRequestDTO(@NotBlank @Size(max = 320) String email,
                                      @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {
        @Override
        public String toString() {
            return "EmailCodeRequestDTO";
        }
    }

    /** 重新请求验证码前的秒数。 */
    public record CodeResponseDTO(int retryAfterSeconds) {
    }

    /** 待激活联系人初次设置密码。 */
    public record ActivateRequestDTO(@NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "ActivateRequestDTO";
        }
    }

    /** 平台账号所属工作区和会话。首次设置密码前只返回激活凭证。 */
    public record LoginResponseDTO(String accountType, String token, String username, String email,
                                   String activationToken, String shopAccessToken) {
        @Override
        public String toString() {
            return "PlatformLoginResponseDTO[" + accountType + "]";
        }
    }
}
