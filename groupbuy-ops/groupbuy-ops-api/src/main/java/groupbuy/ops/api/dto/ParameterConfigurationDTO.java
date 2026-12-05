package groupbuy.ops.api.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/** 运营服务的商城配置和全局参数契约。 */
public final class ParameterConfigurationDTO {

    private ParameterConfigurationDTO() {
    }

    /** 注册商城，回调地址由核心服务校验。 */
    public record RegisterMall(@NotBlank @Size(max = 32) String mallId,
                               @NotBlank @Size(max = 100) String name,
                               @NotBlank @Size(max = 2048) String callbackUrl) {
    }

    /** 修改商城可维护资料。 */
    public record UpdateMallProfile(@NotBlank @Size(max = 100) String name,
                                    @NotBlank @Size(max = 2048) String callbackUrl) {
    }

    /** 设置新版商城接口的启停状态。 */
    public record SetMallEnabled(@NotNull Boolean enabled) {
    }

    /** 商城接入参数的列表行。 */
    public record MallResponse(String mallId, String name, boolean enabled, String callbackUrl) {
    }

    /** 首次签发或轮换后仅当次返回的明文凭证。 */
    public record CredentialResponse(String mallId, String token) {
        @Override
        public String toString() {
            return "CredentialResponse[mallId=" + mallId + "]";
        }
    }

    /** 设置动态参数，空字符串表示空黑名单。 */
    public record UpdateParameter(@NotNull @Size(max = 2048) String value) {
    }

    /** 全局参数已保存值。 */
    public record ParameterResponse(String key, String value) {
    }
}
