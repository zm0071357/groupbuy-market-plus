package groupbuy.market.plus.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;

/** 商城补查拼团订单、组队及资金退款状态的响应。金额单位为元。 */
public record MallOrderStatusResponseDTO(String outTradeNo, String orderId, String teamId, Long activityId,
                                         Integer orderStatus, Integer teamStatus, BigDecimal payPrice, Date payDeadline,
                                         String refundStatus, String outRefundNo, Instant refundCompletedAt,
                                         BigDecimal reportedPaidAmount, Date reportedPaidAt) {
}
