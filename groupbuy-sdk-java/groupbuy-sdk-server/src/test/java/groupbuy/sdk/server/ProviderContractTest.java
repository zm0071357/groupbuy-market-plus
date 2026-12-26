package groupbuy.sdk.server;

import com.fasterxml.jackson.databind.*;
import groupbuy.sdk.server.provider.*;
import groupbuy.sdk.server.protocol.*;
import groupbuy.sdk.model.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.math.BigDecimal;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class ProviderContractTest {
    static final String MALL = "1000000001", TOKEN = "demo-12345678901234567890123456789";
    static final ObjectMapper JSON = new ObjectMapper();
    private final Sku sku = Sku.builder().skuId("TEA-001").name("清和茶礼").status("SELLABLE")
            .originalPrice(new BigDecimal("99")).build();

    private GroupBuyReceiver receiver() {
        return GroupBuyReceiver.builder(MALL)
                .authorization(new AuthorizationProvider() {
                    public ShopGrant verifyShop(ShopGrantQuery q) {
                        return new ShopGrant("ALLOWED","MANAGE","1","ACTIVE","1","清和茶铺");
                    }
                    public OperationsGrant verifyOperations(OperationsGrantQuery q) { return new OperationsGrant("ALLOWED", "1"); }
                })
                .shops(q -> new ShopBatch(Collections.singletonList(new ShopInfo("qinghe-01","清和茶铺","ACTIVE"))))
                .sku(new SkuProvider() {
                    public SkuPage search(SkuSearchQuery q) { return new SkuPage(Collections.singletonList(sku), null); }
                    public SkuVerification verify(SkuVerifyQuery q) {
                        return SkuVerification.builder().items(Collections.singletonList(sku)).shopEligibility("ACTIVE")
                                .shopEligibilityChangedAt(Instant.parse("2026-12-01T00:00:00Z")).build();
                    }
                }).customer(q -> new CustomerProfile(Instant.parse("2026-11-30T10:00:00Z"), 0L, Collections.emptyList()))
                .build();
    }

    @Test void followsBothResponseShapes() throws Exception {
        GroupBuyReceiver server = receiver();
        for (String id : Arrays.asList("S01","S01-operations","S02","S03","S04","S05")) {
            JsonNode s = JSON.readTree(getClass().getResourceAsStream("/contracts/groupbuy/v1/receiver/"+id+".json"));
            String path = s.get("path").asText().split("\\?")[0];
            OutboundResponse r = server.handle(new InboundRequest(s.get("method").asText(), path,
                    Collections.emptyMap(), "user-1001", JSON.writeValueAsBytes(s.get("request"))));
            assertEquals(200, r.getStatus(), id);
            JsonNode response = JSON.readTree(r.getBody());
            if ("S05".equals(id)) {
                assertFalse(response.has("data"));
                assertEquals(0, response.get("completedOrderCount").asInt());
                assertTrue(response.get("audienceTagIds").isEmpty());
            } else {
                assertEquals("0000",response.get("code").asText());
                assertEquals(s.at("/response/data/items"),response.at("/data/items"));
                assertEquals(s.at("/response/data/decision"),response.at("/data/decision"));
            }
        }
    }
}
