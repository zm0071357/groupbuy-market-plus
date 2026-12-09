package groupbuy.ops.api.dto;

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

    /** 平台账号所在工作区和对应的 Bearer 会话。尚未绑定验证邮箱时，email 为空。 */
    public record LoginResponseDTO(String accountType, String token, String username, String email) {
        @Override
        public String toString() {
            return "PlatformLoginResponseDTO[" + accountType + "]";
        }
    }
}
