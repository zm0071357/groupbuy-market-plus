package groupbuy.ops.api.activity.enforcement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** 平台违规下架查询与操作协议。 */
public final class ActivityEnforcementDTO {
    private ActivityEnforcementDTO() {}

    /** 日常活动使用排期编号，大促商品填写报名编号与大促编号。 */
    public record TakedownRequest(@NotBlank String type, @NotBlank @Size(max = 36) String id,
                                  @Size(max = 19) String campaignId, @NotBlank @Size(max = 32) String mallId,
                                  @NotBlank String merchantId, @NotBlank String reason) {}

    /** 监管列表和处置结果，审核原因只返回给平台运营。 */
    public record ActivityResponse(String type, String id, String campaignId, String mallId, String merchantId,
                                   String name, String status, String activityId, String skuId, String reason,
                                   String operatorId, Instant requestedAt, Instant completedAt) {}

    /** 监管结果分页。 */
    public record PageResponse(List<ActivityResponse> items, boolean hasMore) {}
}
