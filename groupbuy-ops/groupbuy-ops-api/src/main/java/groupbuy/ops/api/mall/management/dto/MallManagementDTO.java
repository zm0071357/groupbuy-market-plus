package groupbuy.ops.api.mall.management.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** 已接入商城的列表、登记和维护协议。 */
public final class MallManagementDTO {
    public static final String MALL_ID_PATTERN = "[a-z0-9][a-z0-9_-]{0,31}";
    private static final String MALL_NAME_PATTERN = "[^\\p{Cc}]+";

    private MallManagementDTO() {
    }

    /** 列表展示正式商城资料。 */
    public record MallResponseDTO(String mallId, String name, boolean enabled) {
    }

    /** 直接登记时提交商城标识和名称。 */
    public record RegisterRequestDTO(@NotNull @Pattern(regexp = MALL_ID_PATTERN) String mallId,
                                     @NotBlank @Size(max = 100) @Pattern(regexp = MALL_NAME_PATTERN) String name) {
    }

    /** 资料维护只允许更新商城名称。 */
    public record UpdateNameRequestDTO(@NotBlank @Size(max = 100) @Pattern(regexp = MALL_NAME_PATTERN) String name) {
    }

    /** 指定商城新的接入状态。 */
    public record UpdateEnabledRequestDTO(@NotNull Boolean enabled) {
    }

    /** 商城可用玩法。空列表表示全部关闭。 */
    public record SetGameplayRequestDTO(@NotNull @Size(max = 4) List<@NotNull @Size(max = 14) String> allowedPlayTypes) {
    }

    /** 商城当前的玩法授权及最近一次变更。 */
    public record GameplayDTO(List<String> allowedPlayTypes, GameplayChangeDTO latestChange) {
    }

    /** 该商城玩法授权的审计信息。 */
    public record GameplayChangeDTO(String actorId, Instant changedAt, String description) {
    }

    /** 仅在登记或轮换成功时返回新凭证明文。 */
    public record CredentialResponseDTO(String mallId, String token) {
        @Override
        public String toString() {
            return "CredentialResponseDTO[mallId=" + mallId + "]";
        }
    }
}
