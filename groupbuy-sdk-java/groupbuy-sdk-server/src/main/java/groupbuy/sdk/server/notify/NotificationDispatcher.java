package groupbuy.sdk.server.notify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import groupbuy.sdk.model.*;
import groupbuy.sdk.protocol.JsonCodec;
import groupbuy.sdk.server.protocol.*;
import groupbuy.sdk.server.security.WebhookVerifier;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Supplier;
import static groupbuy.sdk.protocol.Checks.*;
import static groupbuy.sdk.server.protocol.OutboundResponse.text;

/** 协议层只做鉴权、校验与同步分发，不在业务事务提交前应答。 */
public final class NotificationDispatcher {
    private final String mallId;
    private final TradeNotificationHandler handler;
    private final WebhookVerifier verifier;

    public NotificationDispatcher(String mallId, TradeNotificationHandler handler, WebhookVerifier verifier) {
        this.mallId = mall(mallId);
        this.handler = Objects.requireNonNull(handler);
        this.verifier = Objects.requireNonNull(verifier);
    }

    /** 商城明确确认接收后才输出平台要求的纯文本。 */
    public OutboundResponse dispatch(InboundRequest request) {
        try {
            String content = request.single("Content-Type");
            if (content == null || !content.split(";",2)[0].trim().equalsIgnoreCase("application/json")) return text(415,"CONTENT_TYPE");
            if (!verifier.verify(request)) return text(401,"INVALID_SIGNATURE");
        } catch (RuntimeException unavailable) { return text(503,"VERIFICATION_UNAVAILABLE"); }
        Supplier<Receipt> callback;
        try {
            byte[] body = request.getBody();
            ObjectNode data = JsonCodec.read(body);
            String event = id(data.path("eventId").textValue(), 128, "eventId");
            if (!event.equals(request.single("X-GroupBuy-Event-Id"))) return text(401,"WRONG_EVENT");
            if (!mallId.equals(data.path("mallId").textValue())) return text(403,"WRONG_MALL");
            String shop = id(data.path("merchantId").textValue(),128,"merchantId");
            String team = id(data.path("teamId").textValue(),32,"teamId");
            require(data.path("activityId").isIntegralNumber() && data.get("activityId").canConvertToLong(),"activityId");
            long activity = data.get("activityId").longValue();
            String digest = digest(body);
            switch (data.path("type").asText()) {
                case "TEAM_COMPLETED":
                    List<String> orders = orders(data);
                    String mode = data.path("completionMode").textValue();
                    Integer real = null, filled = null;
                    if (data.hasNonNull("completionMode")) {
                        if (!"VIRTUAL".equals(mode)) return text(422,"UNKNOWN_MODE");
                        require(data.path("realPaidCount").isInt() && data.path("virtualFilledCount").isInt(), "人数");
                        real = data.get("realPaidCount").intValue();
                        filled = data.get("virtualFilledCount").intValue();
                        require(real == orders.size() && filled > 0, "虚拟成团人数");
                    }
                    TeamCompleted completed = new TeamCompleted(event,mallId,shop,activity,team,digest,orders,mode,real,filled);
                    callback = () -> handler.onTeamCompleted(completed);
                    break;
                case "TEAM_TIMEOUT":
                    TeamTimeout timeout = new TeamTimeout(event,mallId,shop,activity,team,digest,orders(data));
                    callback = () -> handler.onTeamTimeout(timeout);
                    break;
                case "ORDER_CLOSE_REQUIRED":
                    OrderCloseRequired close = new OrderCloseRequired(event,mallId,shop,activity,team,digest,
                            id(data.path("orderId").textValue(),32,"orderId"), order(data.path("outTradeNo").textValue()));
                    callback = () -> handler.onOrderCloseRequired(close);
                    break;
                default: return text(422,"UNKNOWN_EVENT");
            }
        } catch (IOException | IllegalArgumentException invalid) { return text(400,"INVALID_EVENT"); }
        try {
            Receipt result = callback.get();
            if (result == Receipt.ACCEPTED || result == Receipt.DUPLICATE) return text(200,"success");
            if (result == Receipt.CONFLICT) return text(409,"EVENT_CONFLICT");
        } catch (RuntimeException failure) { /* 事务或处理失败必须允许平台重投。 */ }
        return text(503,"RETRY");
    }

    private List<String> orders(ObjectNode data) {
        JsonNode array = data.path("outTradeNos");
        require(array.isArray() && array.size() > 0, "outTradeNos");
        Set<String> unique = new LinkedHashSet<>();
        for (JsonNode value : array) require(unique.add(order(value.textValue())), "outTradeNos");
        return new ArrayList<>(unique);
    }

    private String digest(byte[] bytes) {
        try {
            StringBuilder result = new StringBuilder(64);
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) {
                result.append(Character.forDigit((b & 255) >>> 4,16)).append(Character.forDigit(b & 15,16));
            }
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
}
