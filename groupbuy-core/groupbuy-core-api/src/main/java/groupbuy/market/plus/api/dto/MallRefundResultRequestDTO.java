package groupbuy.market.plus.api.dto;

import java.time.Instant;

/** 商城整单退款成功须带退款单号和完成时间。仅历史退款任务带请求号，可上报 FAILED。 */
public record MallRefundResultRequestDTO(String merchantId, String outTradeNo, String refundRequestId, String status,
                                         String outRefundNo, Instant completedAt) {
}
