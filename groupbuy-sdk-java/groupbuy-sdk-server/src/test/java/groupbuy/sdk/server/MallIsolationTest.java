package groupbuy.sdk.server;

import groupbuy.sdk.server.protocol.*;
import groupbuy.sdk.model.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static groupbuy.sdk.server.ProviderContractTest.*;

class MallIsolationTest {
    @Test void queryWithoutMallIdUsesBoundTenantAndOnlyItsOwnToken() {
        AtomicInteger calls = new AtomicInteger();
        GroupBuyReceiver server = GroupBuyReceiver.builder(MALL).bearer(Endpoint.CUSTOMER, TOKEN)
                .customer(q -> {
                    assertEquals(MALL,q.getMallId());
                    calls.incrementAndGet();
                    return new CustomerProfile(null,null,null);
                }).build();
        assertEquals(401, server.handle(request("/customer/eligibility","other")).getStatus());
        assertEquals(200, server.handle(request("/customer/eligibility",TOKEN)).getStatus());
        assertEquals(1,calls.get());
        assertEquals(404,server.handle(request("/sku/search",TOKEN)).getStatus());
    }

    @Test void crossTenantAndInvalidBatchNeverEnterProvider() {
        GroupBuyReceiver server = GroupBuyReceiver.builder(MALL).shops(q -> { throw new AssertionError(); }).build();
        for (String id : Arrays.asList(MALL,"foreign")) {
            String raw="{\"mallId\":\""+id+"\",\"externalShopIds\":[]}";
            assertEquals(id.equals(MALL) ? 400 : 403,server.handle(new InboundRequest("POST","/shop/profile",
                    Collections.emptyMap(),null,raw.getBytes(StandardCharsets.UTF_8))).getStatus());
        }
    }
    private InboundRequest request(String path, String token) {
        return new InboundRequest("GET", path, Collections.singletonMap("Authorization",
                Collections.singletonList("Bearer "+token)), "user", new byte[0]);
    }
}
