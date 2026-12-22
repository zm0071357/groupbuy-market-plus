package groupbuy.ops.api.shop.onboarding.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 商铺入驻申请、补交及审核的 HTTP 数据契约。 */
public final class ShopApplicationDTO {
    private ShopApplicationDTO() {
    }

    /** 首次提报资料，店铺编号由所属商城提供。 */
    public record SubmitRequestDTO(@NotBlank @Size(max = 64) String externalShopId,
                                   @NotBlank @Size(max = 120) String shopName,
                                   @NotBlank @Size(max = 32) String phone,
                                   @NotBlank @Size(max = 254) String email) {
    }

    /** 补交当前版本的已驳回申请，申请编号和店铺编号沿用原值。 */
    public record ResubmitRequestDTO(@NotBlank @Size(max = 120) String shopName,
                                     @NotBlank @Size(max = 32) String phone,
                                     @NotBlank @Size(max = 254) String email,
                                     @NotNull @PositiveOrZero Long version) {
    }

    /** 审核通过后按当前版本为申请开通商铺。 */
    public record ApproveRequestDTO(@NotNull @PositiveOrZero Long version) {
    }

    /** 驳回当前版本的申请，并向所属商城公开原因。 */
    public record RejectRequestDTO(@NotNull @PositiveOrZero Long version, @NotBlank @Size(max = 500) String reason) {
    }

    /** 商城与运营可见的申请进度，账号编号仅在开通成功后有值。 */
    public record ApplicationResponseDTO(long applicationId, String mallId, String externalShopId, String shopName,
                                         String phone, String email, String status, long version, String rejectionReason,
                                         Long shopAccountId, Instant createdAt, Instant updatedAt) {
    }
}
