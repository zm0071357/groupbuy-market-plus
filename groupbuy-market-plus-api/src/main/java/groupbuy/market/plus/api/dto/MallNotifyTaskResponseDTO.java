package groupbuy.market.plus.api.dto;

/** 运营后台查看的商城通知状态，发送状态和退款业务状态分别返回。 */
public record MallNotifyTaskResponseDTO(long id, String eventId, String merchantId, String teamId, String outTradeNo,
                                        String eventType, int notifyStatus, int notifyCount, String refundStatus) {
}
