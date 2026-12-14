package groupbuy.market.plus.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/** notify_task 表中商城回调使用的字段。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MallNotifyTask {
    private Long id;
    private String eventId;
    private Long activityId;
    private String mallId;
    private String merchantId;
    private String teamId;
    private String outTradeNo;
    private Integer taskType;
    private Integer notifyStatus;
    private Integer notifyCount;
    private String parameterJson;
    /** 创建任务时固定的组队回调地址。 */
    private String notifyUrl;
    private String refundStatus;
    private String outRefundNo;
    private Date completedAt;
}
