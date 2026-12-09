package groupbuy.merchant.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 商家平台注册和登录接口的请求及结果。 */
public final class MerchantAuthDTO {

    private MerchantAuthDTO() {
    }

    /** 注册验证码发往此邮箱。 */
    public record RegistrationCodeRequest(@NotBlank @Size(max = 320) String email) {
    }

    /** 页面从该秒数开始计算重发等待时间。 */
    public record RegistrationCodeResponse(int retryAfterSeconds) {
    }

    /** 邮箱、注册验证码和密码仅用于完成本次注册。 */
    public record RegisterRequest(@NotBlank @Size(max = 320) String email,
                                  @NotBlank @Size(max = 6) String verificationCode,
                                  @NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "RegisterRequest";
        }
    }

    /** 商家或商城开发者使用邮箱和密码登录。 */
    public record LoginRequest(@NotBlank @Size(max = 320) String email,
                               @NotBlank @Size(max = 72) String password) {
        @Override
        public String toString() {
            return "LoginRequest";
        }
    }

    /** 仅在建立会话时返回 Bearer 令牌。 */
    public record LoginResponse(String token, CurrentUserResponse user) {
        @Override
        public String toString() {
            return "LoginResponse";
        }
    }

    /** 当前账号身份及适用的落地页面。 */
    public record CurrentUserResponse(long id, String email, String role, String landingPath) {
    }
}
