package groupbuy.ops.api.dto;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.time.Instant;

/** 商城入驻申请及内部运营处理的 HTTP 协议。 */
public final class MallApplicationDTO {

    private MallApplicationDTO() {
    }

    /** 申请人提交的资料，商城标识补交时不可更改。 */
    public record Submit(@NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,31}") String mallId,
                         @NotBlank @Size(max = 100) String name,
                         @NotBlank @Size(max = 2048) String callbackUrl,
                         @NotBlank @Size(max = 100) String contactName,
                         @NotBlank @Size(max = 200) String contactInfo) {
    }

    /** 内部运营提供并反馈给申请人的驳回原因。 */
    public record Reject(@NotBlank @Size(max = 500) String reason) {
    }

    /** 内部运营确认的联调结果与说明。 */
    public record Commission(@NotNull Boolean passed, @NotBlank @Size(max = 500) String note) {
    }

    /** 内部运营查看的完整申请。 */
    public record Application(long id, String mallId, String name, String callbackUrl, String contactName,
                              String contactInfo, String status, String rejectionReason, boolean commissionPassed,
                              String commissionNote, Instant createdAt, Instant updatedAt) {
    }

    /** 外部申请人可查阅的申请进度，不含内部联调备注。 */
    public record Progress(long id, String mallId, String name, String callbackUrl, String contactName,
                           String contactInfo, String status, String rejectionReason, Instant createdAt,
                           Instant updatedAt) {
    }
}
