package groupbuy.ops.api.mall.onboarding.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 商城入驻及历史内网申请的数据契约。 */
public final class MallApplicationDTO {
    private MallApplicationDTO() {
    }

    /** 商城申请人可填写的资料，商城编号由平台分配。 */
    public record SubmitRequestDTO(@NotBlank @Size(max = 100) String name,
                         @NotBlank @Size(max = 2048) String callbackUrl,
                         @NotBlank @Size(max = 100) String contactName,
                         @NotBlank @Size(max = 200) String contactInfo) {
    }

    /** 对指定版本的已驳回申请补交商城资料。 */
    public record ResubmitRequestDTO(@NotNull @PositiveOrZero Long version,
                           @NotBlank @Size(max = 100) String name,
                           @NotBlank @Size(max = 2048) String callbackUrl,
                           @NotBlank @Size(max = 100) String contactName,
                           @NotBlank @Size(max = 200) String contactInfo) {
    }

    /** 审核通过或重试登记指定版本的申请。 */
    public record ChangeRequestDTO(@NotNull @PositiveOrZero Long version) {
    }

    /** 驳回指定版本的申请，原因反馈给申请人。 */
    public record RejectRequestDTO(@NotNull @PositiveOrZero Long version, @NotBlank @Size(max = 500) String reason) {
    }

    /** 运营使用的申请详情，历史申请经营主体和站点可为空。 */
    public record ApplicationResponseDTO(long id, String mallId, String name, String legalEntity, String website,
                              String contactName, String contactInfo, String status, String rejectionReason,
                              Instant createdAt, Instant updatedAt, long version, boolean openingPending) {
    }

    /** 旧内网入口可读取历史的申请字段与进度。 */
    public record ProgressResponseDTO(long id, String mallId, String name, String callbackUrl, String contactName,
                           String contactInfo, String status, String rejectionReason, boolean openingPending,
                           Instant createdAt, Instant updatedAt, long version) {
    }
}
