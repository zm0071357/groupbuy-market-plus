package groupbuy.ops.infrastructure.dao.po;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** 平台监管查询和关停任务的数据库映射。 */
@Getter
@Setter
public class ActivityEnforcementPO {
    private String type;
    private String id;
    private Long campaignId;
    private String mallId;
    private String merchantId;
    private String name;
    private String status;
    private String activityId;
    private String skuId;
    private String reason;
    private Long operatorId;
    private Instant requestedAt;
    private Instant completedAt;
}
