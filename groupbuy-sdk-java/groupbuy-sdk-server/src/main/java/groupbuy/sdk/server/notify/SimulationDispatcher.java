package groupbuy.sdk.server.notify;

import com.fasterxml.jackson.databind.JsonNode;
import groupbuy.sdk.protocol.JsonCodec;
import groupbuy.sdk.server.protocol.InboundRequest;
import groupbuy.sdk.server.protocol.OutboundResponse;
import groupbuy.sdk.server.security.WebhookVerifier;
import java.io.IOException;
import java.util.*;
import static groupbuy.sdk.server.protocol.OutboundResponse.text;

/** 独立验签域、消息格式和处理器，绝不转发给正式交易处理器。 */
public final class SimulationDispatcher {
    private final String mallId;
    private final SimulationHandler handler;
    private final WebhookVerifier verifier;

    public SimulationDispatcher(String mallId, SimulationHandler handler, WebhookVerifier verifier) {
        this.mallId = mallId;
        this.handler = Objects.requireNonNull(handler);
        this.verifier = Objects.requireNonNull(verifier);
    }

    /** 只接受明确标识的合成事件。 */
    public OutboundResponse dispatch(InboundRequest request) {
        String content = request.single("Content-Type");
        if (content == null || !"application/json".equalsIgnoreCase(content.split(";",2)[0].trim())) return text(415,"CONTENT_TYPE");
        try {
            if (!verifier.verifySimulation(request)) return text(401,"INVALID_TEST_SIGNATURE");
            JsonNode data = JsonCodec.read(request.getBody());
            if (!mallId.equals(data.path("mallId").textValue())) return text(403,"WRONG_MALL");
            String id = data.path("eventId").asText();
            String scenario = data.path("scenario").asText();
            String action = data.path("action").asText();
            JsonNode list = data.path("orders");
            if (!"TEST_ONLY".equals(data.path("type").textValue()) || !id.matches("TEST_[A-Za-z0-9_-]{1,96}")
                    || !id.equals(request.single("X-GroupBuy-Event-Id")) || !scenario.matches("[A-Z_]{1,40}")
                    || !action.matches("[A-Z_]{1,40}") || !list.isArray() || list.size() < 1 || list.size() > 8) {
                return text(400,"INVALID_TEST_EVENT");
            }
            List<String> orders = new ArrayList<>();
            for (JsonNode order : list) {
                if (!order.asText().matches("TEST_[A-Za-z0-9_-]{1,58}")) return text(400,"INVALID_TEST_ORDER");
                orders.add(order.asText());
            }
            boolean ok = handler.receive(new SimulationHandler.Event(mallId,id,scenario,action,orders));
            return ok ? text(200,"test-success") : text(503,"TEST_RETRY");
        } catch (IOException invalid) { return text(400,"INVALID_TEST_EVENT"); }
        catch (RuntimeException failure) { return text(503,"TEST_UNAVAILABLE"); }
    }
}
