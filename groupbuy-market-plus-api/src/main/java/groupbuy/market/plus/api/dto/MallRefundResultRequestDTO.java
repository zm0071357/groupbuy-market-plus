package groupbuy.market.plus.api.dto;

import java.time.Instant;

/** 商城以原退款请求号回传 SUCCEEDED 或 FAILED，成功须带退款单号和完成时间。 */
public record MallRefundResultRequestDTO(String merchantId, String outTradeNo, String refundRequestId, String status,
                                         String outRefundNo, Instant completedAt) {
}
