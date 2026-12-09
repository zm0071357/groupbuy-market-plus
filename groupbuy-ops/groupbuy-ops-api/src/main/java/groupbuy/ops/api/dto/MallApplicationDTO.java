package groupbuy.ops.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** 商城入驻申请、审核与开通接口的数据契约。 */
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

    /** 已审核通过的申请可更新指定版本的 HTTPS 回调地址。 */
    public record UpdateCallbackRequestDTO(@NotNull @PositiveOrZero Long version,
                                 @NotBlank @Size(max = 2048) String callbackUrl) {
    }

    /** 审核通过或开通指定版本的申请。 */
    public record ChangeRequestDTO(@NotNull @PositiveOrZero Long version) {
    }

    /** 驳回指定版本的申请，原因反馈给申请人。 */
    public record RejectRequestDTO(@NotNull @PositiveOrZero Long version, @NotBlank @Size(max = 500) String reason) {
    }

    /** 对指定版本所使用的回调地址记录联调结果。 */
    public record CommissionRequestDTO(@NotNull @PositiveOrZero Long version, @NotNull Boolean passed,
                             @NotBlank @Size(max = 500) String note) {
    }

    /** 运营使用的完整申请视图，商城编号在分配前为空，当前地址没有有效联调结果时联调状态为空。 */
    public record ApplicationResponseDTO(long id, String mallId, String name, String callbackUrl, String contactName,
                              String contactInfo, String status, String rejectionReason, Boolean commissionPassed,
                              String commissionNote, Instant createdAt, Instant updatedAt, long version,
                              boolean openingPending) {
    }

    /** 申请人可见的申请进度。 */
    public record ProgressResponseDTO(long id, String mallId, String name, String callbackUrl, String contactName,
                           String contactInfo, String status, String rejectionReason, boolean openingPending,
                           Instant createdAt, Instant updatedAt, long version) {
    }

    /** 首次开通可返回凭证明文，成功重放的凭证为空。 */
    public record CredentialResponseDTO(String mallId, String token) {
    }
}
