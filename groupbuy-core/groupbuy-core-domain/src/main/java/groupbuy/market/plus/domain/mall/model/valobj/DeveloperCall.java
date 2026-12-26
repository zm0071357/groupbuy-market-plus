package groupbuy.market.plus.domain.mall.model.valobj;

import java.time.Instant;
import java.util.UUID;

/** 可供商城排查的一次调用。无正文、用户、凭证、URL、签名和异常原文。 */
public record DeveloperCall(String mallId, String kind, String operation, String requestId, String relatedId,
                            boolean testMode, boolean succeeded, String code, Integer httpStatus, int elapsedMs,
                            String outTradeNo, String orderId, String teamId, String eventId, Instant createdAt, Integer attempt) {
    public static String newId() { return UUID.randomUUID().toString(); }
    public static int elapsed(long start) {
        return (int)Math.min(Integer.MAX_VALUE, Math.max(0, (System.nanoTime()-start)/1_000_000));
    }
    public static String reference(String value) {
        return value != null && value.matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}") ? value : null;
    }
    private static String valid(String value) {
        return value != null && value.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}") ? value : null;
    }
    public DeveloperCall {
        code = code != null && code.matches("[A-Za-z0-9_-]{1,64}") ? code : "UNKNOWN";
        outTradeNo = valid(outTradeNo);
        orderId = valid(orderId);
        teamId = valid(teamId);
        relatedId = reference(relatedId);
    }
}
