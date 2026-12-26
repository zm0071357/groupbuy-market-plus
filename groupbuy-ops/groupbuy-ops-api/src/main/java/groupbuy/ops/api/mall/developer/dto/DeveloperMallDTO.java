package groupbuy.ops.api.mall.developer.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 开发者工作区及平台申诉审核的 HTTP 契约。 */
public final class DeveloperMallDTO {
    private DeveloperMallDTO() {
    }

    public record AccessResponseDTO(String mallId, String mallName, boolean owner, List<String> permissions) {
    }

    public record MemberResponseDTO(String accountId, String displayName, boolean owner, List<String> permissions) {
    }

    public record InvitationResponseDTO(String id, String mallId, String mallName, String email,
                                        List<String> permissions, String expiresAt, String status) {
    }

    public record TransferResponseDTO(String id, String mallId, String mallName, String type, String status,
                                      String fromAccountId, String toAccountId, String evidence, String reviewNote,
                                      String createdAt) {
    }

    public record PageResponseDTO<T>(List<T> items, String nextAfter) {
    }

    public record PermissionsRequestDTO(@NotNull @Size(max = 5) List<@NotBlank String> permissions) {
    }

    public record InvitationRequestDTO(@NotBlank @Size(max = 254) String email,
                                       @NotNull @Size(max = 5) List<@NotBlank String> permissions) {
    }

    public record TransferRequestDTO(@NotBlank @Size(max = 19) String accountId) {
    }

    public record RecoveryRequestDTO(@NotBlank @Size(max = 32) String mallId,
                                     @NotBlank @Size(max = 1000) String evidence) {
    }

    public record RecoveryReviewRequestDTO(@NotNull Boolean approved, @NotBlank @Size(max = 500) String reason) {
    }

    /** 页面上次读取的版本，禁止盲写。 */
    public record WebhookChangeDTO(@NotNull @Min(0) @Max(2147483646) Integer revision) {}

    /** 状态接口永远不返回密钥。 */
    public record WebhookStatusDTO(int revision, Integer activeVersion, boolean pending, boolean legacy, boolean ready, String changedAt) {}

    /** 仅在本次生成响应中返回。 */
    public record WebhookSecretDTO(int version, String secret) {
        @Override
        public String toString() { return "WebhookSecretDTO[version=" + version + "]"; }
    }
}
