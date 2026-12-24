package groupbuy.ops.api.mall.management.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** 已接入商城的列表、登记和维护协议。 */
public final class MallManagementDTO {
    public static final String MALL_ID_PATTERN = "[a-z0-9][a-z0-9_-]{0,31}";
    private static final String MALL_NAME_PATTERN = "[^\\p{Cc}]+";

    private MallManagementDTO() {
    }

    /** 列表展示正式商城资料。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MallResponseDTO(String mallId, String name, boolean enabled, String scope, String notifyType,
                                  String callbackUrl, String mqExchange, String mqRoutingKey, Long ownerAccountId) {
    }

    /** 登记表单显示的可选首任负责人。 */
    public record InternalDeveloperResponseDTO(long id, String username, String displayName) {
    }

    /** 直接登记时提交商城标识、名称及内部商城的负责人。 */
    public record RegisterRequestDTO(@NotNull @Pattern(regexp = MALL_ID_PATTERN) String mallId,
                                     @NotBlank @Size(max = 100) @Pattern(regexp = MALL_NAME_PATTERN) String name,
                                     @Size(max = 4) String notifyType, @Size(max = 2048) String callbackUrl,
                                     @Size(max = 255) String mqExchange, @Size(max = 255) String mqRoutingKey,
                                     @Positive Long ownerAccountId) {
    }

    /** 外部商城仅编辑名称，内部商城可一并设置交易通知通道。 */
    public record UpdateNameRequestDTO(@NotBlank @Size(max = 100) @Pattern(regexp = MALL_NAME_PATTERN) String name,
                                     @Size(max = 4) String notifyType, @Size(max = 2048) String callbackUrl,
                                     @Size(max = 255) String mqExchange, @Size(max = 255) String mqRoutingKey) {
    }

    /** 保存内部商城的 HTTPS 或 MQ 通知方式。 */
    public record UpdateNotificationRequestDTO(@NotBlank @Pattern(regexp = "HTTP|MQ") String notifyType,
                                                @Size(max = 2048) String callbackUrl,
                                                @Size(max = 255) String mqExchange,
                                                @Size(max = 255) String mqRoutingKey) {
    }

    /** 指定商城新的接入状态。 */
    public record UpdateEnabledRequestDTO(@NotNull Boolean enabled) {
    }

    /** 仅在登记或轮换成功时返回新凭证明文。 */
    public record CredentialResponseDTO(String mallId, String token) {
        @Override
        public String toString() {
            return "CredentialResponseDTO[mallId=" + mallId + "]";
        }
    }
}
