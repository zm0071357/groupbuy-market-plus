package groupbuy.sdk.server;

import groupbuy.sdk.model.*;
import groupbuy.sdk.server.notify.*;
import groupbuy.sdk.server.protocol.*;
import groupbuy.sdk.server.security.WebhookVerifier;
import org.junit.jupiter.api.Test;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static groupbuy.sdk.server.ProviderContractTest.*;

class NotificationDispatcherTest implements TradeNotificationHandler {
    private final byte[] key = new byte[32];
    private final Clock clock = Clock.fixed(Instant.ofEpochSecond(1700000000), ZoneOffset.UTC);
    private Receipt result = Receipt.ACCEPTED;
    private int handled;
    private String type;
    public Receipt onTeamCompleted(TeamCompleted e) {
        type = e.getCompletionMode() == null ? "completed" : "virtual";
        assertEquals(64, e.getPayloadDigest().length());
        handled++;
        return result;
    }
    public Receipt onTeamTimeout(TeamTimeout e) { handled++; type = "timeout"; return result; }
    public Receipt onOrderCloseRequired(OrderCloseRequired e) { handled++; type = "close"; return result; }

    private InboundRequest signed(String body, int delta, boolean tamper) throws Exception {
        String time = Long.toString(clock.instant().getEpochSecond() + delta);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        StringBuilder hex = new StringBuilder();
        for (byte b : mac.doFinal((time+"\n"+body).getBytes(StandardCharsets.UTF_8))) hex.append(String.format("%02x", b&255));
        Map<String,List<String>> headers = new HashMap<>();
        headers.put("X-GroupBuy-Timestamp",Collections.singletonList(time));
        headers.put("x-groupbuy-event-id",Collections.singletonList(JSON.readTree(body).get("eventId").asText()));
        headers.put("X-GroupBuy-Signature",Collections.singletonList(hex.toString()));
        headers.put("Content-Type",Collections.singletonList("application/json; charset=utf-8"));
        return new InboundRequest("POST","/trade/notify",headers,null,
                (body+(tamper ? "\n":"")).getBytes(StandardCharsets.UTF_8));
    }

    @Test void verifiesRawBytesAndHandlesOnlyReliableReceipts() throws Exception {
        String old = Base64.getEncoder().encodeToString(key);
        byte[] nextKey = new byte[32];
        Arrays.fill(nextKey,(byte)1);
        String next = Base64.getEncoder().encodeToString(nextKey);
        List<String> keys = new ArrayList<>(Arrays.asList(next,old));
        GroupBuyReceiver server = GroupBuyReceiver.builder(MALL).notifications(this,
                new WebhookVerifier(() -> keys, clock, 300)).build();
        String body = "";
        for (String name : Arrays.asList("completed","timeout","virtual","close")) {
            body = JSON.readTree(getClass().getResourceAsStream("/contracts/groupbuy/v1/notify/"+name+".json")).get("raw").asText();
            assertEquals("success",new String(server.handle(signed(body,-300,false)).getBody(),StandardCharsets.UTF_8));
            assertEquals(name,type);
        }
        assertEquals(401,server.handle(signed(body,301,false)).getStatus());
        assertEquals(401,server.handle(signed(body,-301,false)).getStatus());
        assertEquals(401,server.handle(signed(body,0,true)).getStatus());
        assertEquals(403,server.handle(signed(body.replace(MALL,"other"),0,false)).getStatus());
        assertEquals(422,server.handle(signed(body.replace("ORDER_CLOSE_REQUIRED","OTHER"),0,false)).getStatus());
        assertEquals(4,handled);
        result = Receipt.RETRY;
        assertEquals(503,server.handle(signed(body,0,false)).getStatus());
        result = null;
        assertEquals(503,server.handle(signed(body,0,false)).getStatus());
        result = Receipt.DUPLICATE;
        assertEquals(200,server.handle(signed(body,300,false)).getStatus());
        keys.remove(old);
        assertEquals(401,server.handle(signed(body,0,false)).getStatus());
    }
}
