package groupbuy.ops.api.shop.access.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 单店跳转及会话建立的外部协议。 */
public final class ShopSsoDTO {
    private ShopSsoDTO() {
    }

    public record LaunchRequestDTO(@NotBlank String operatorId, @NotBlank String mallSessionId,
                                   String externalShopId, String scope) {
    }

    public record LaunchResponseDTO(String launchUrl, int expiresInSeconds) {
        @Override
        public String toString() {
            return "LaunchResponseDTO[expiresInSeconds=" + expiresInSeconds + "]";
        }
    }

    public record ExchangeRequestDTO(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String launchCode) {
        @Override
        public String toString() {
            return "ExchangeRequestDTO";
        }
    }

    /** 商城级会话响应，供商城运营工作区使用。 */
    public record OperationsExchangeResponseDTO(String workspaceToken, String mallId, String mallName,
                                                int idleTimeoutSeconds) {
        @Override
        public String toString() {
            return "OperationsExchangeResponseDTO[mallId=" + mallId + "]";
        }
    }

    public record ExchangeResponseDTO(String workspaceToken, String mallId, String mallName, String merchantId,
                                      String shopName, String permission, String shopEligibility,
                                      int idleTimeoutSeconds) {
        @Override
        public String toString() {
            return "ExchangeResponseDTO[mallId=" + mallId + ", merchantId=" + merchantId + "]";
        }
    }
}
