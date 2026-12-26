package groupbuy.sdk.server;

import groupbuy.sdk.server.notify.*;
import groupbuy.sdk.server.protocol.*;
import groupbuy.sdk.server.security.WebhookVerifier;
import groupbuy.sdk.model.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 模拟回调必须在协议、路径、业务处理器三个维度与正式投递隔离。 */
class SimulationTest {
    private final byte[] key = new byte[32];
    private final WebhookVerifier verifier = new WebhookVerifier(() -> Collections.singletonList(
            Base64.getEncoder().encodeToString(key)),Clock.fixed(Instant.ofEpochSecond(1000),ZoneOffset.UTC),300);

    private InboundRequest request(String path, boolean test, String mall) throws Exception {
        String raw = "{\"type\":\"TEST_ONLY\",\"eventId\":\"TEST_RUN_1\",\"mallId\":\"" + mall
                + "\",\"scenario\":\"TEAM_SUCCESS\",\"action\":\"TEAM_COMPLETED\",\"orders\":[\"TEST_ORDER_1\"]}";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key,"HmacSHA256"));
        StringBuilder hex = new StringBuilder();
        for (byte b : mac.doFinal(((test ? "GROUPBUY_TEST_V1\n" : "") + "1000\n" + raw).getBytes(StandardCharsets.UTF_8))) {
            hex.append(String.format("%02x", b & 255));
        }
        Map<String,List<String>> headers = new HashMap<>();
        headers.put("Content-Type",Collections.singletonList("application/json"));
        headers.put("X-GroupBuy-Timestamp",Collections.singletonList("1000"));
        headers.put("X-GroupBuy-Event-Id",Collections.singletonList("TEST_RUN_1"));
        headers.put("X-GroupBuy-Signature",Collections.singletonList(hex.toString()));
        if (test) headers.put("X-GroupBuy-Test",Collections.singletonList("v1"));
        return new InboundRequest("POST",path,headers,null,raw.getBytes(StandardCharsets.UTF_8));
    }

    @Test void neverInvokesRealOrderHandlers() throws Exception {
        TradeNotificationHandler real = new TradeNotificationHandler() {
            public Receipt onTeamCompleted(TeamCompleted e) { throw new AssertionError(); }
            public Receipt onTeamTimeout(TeamTimeout e) { throw new AssertionError(); }
            public Receipt onOrderCloseRequired(OrderCloseRequired e) { throw new AssertionError(); }
        };
        String path = "/trade/test-notify";
        assertEquals(404,GroupBuyReceiver.builder("a").notifications(real,verifier).build()
                .handle(request(path,true,"a")).getStatus());
        AtomicInteger probes = new AtomicInteger();
        GroupBuyReceiver server = GroupBuyReceiver.builder("a").notifications(real,verifier)
                .simulations(event -> {probes.incrementAndGet(); return true;},verifier).build();
        assertEquals("test-success",new String(server.handle(request(path,true,"a")).getBody(),StandardCharsets.UTF_8));
        assertEquals(401,server.handle(request(path,false,"a")).getStatus());
        assertEquals(403,server.handle(request(path,true,"b")).getStatus());
        assertNotEquals(200,server.handle(request("/trade/notify",true,"a")).getStatus());
        assertNotEquals(200,server.handle(request("/trade/notify",false,"a")).getStatus());
        assertEquals(1,probes.get());
    }
}
