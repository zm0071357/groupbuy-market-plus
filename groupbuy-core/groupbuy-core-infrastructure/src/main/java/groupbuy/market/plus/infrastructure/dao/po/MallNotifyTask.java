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
    /** 创建任务时固定的投递方式，取值 HTTP 或 MQ。 */
    private String notifyType;
    /** 创建任务时固定的 HTTPS 地址，MQ 任务为空。 */
    private String notifyUrl;
    /** 创建任务时固定的 RabbitMQ 路由键，HTTP 任务为空。 */
    private String notifyMQ;
    /** 创建任务时固定的 RabbitMQ 交换机，HTTP 任务为空。 */
    private String notifyExchange;
    private String refundStatus;
    private String outRefundNo;
    private Date completedAt;
}
