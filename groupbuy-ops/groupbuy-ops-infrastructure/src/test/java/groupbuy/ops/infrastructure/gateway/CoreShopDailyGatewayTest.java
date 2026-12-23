package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CoreShopDailyGatewayTest {
    @Test
    void sendsTrustedSkuOwnerAndUsesPublicationKeyRatherThanBusinessId() throws IOException {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var query = new AtomicReference<String>();
        var path = new AtomicReference<String>();
        var body = new AtomicReference<String>();
        server.createContext("/internal/ops/v1/shop-daily/conflict", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            respond(exchange, "{\"code\":\"0000\",\"data\":{\"conflict\":true}}");
        });
        server.createContext("/internal/ops/v1/shop-daily/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, "{\"code\":\"0000\",\"data\":{\"activityId\":\"99881\"}}");
        });
        server.start();
        try {
            var mapper = new ObjectMapper();
            var gateway = new CoreShopDailyGateway("http://127.0.0.1:" + server.getAddress().getPort(), "a".repeat(32), mapper);
            var start = Instant.parse("2027-01-01T10:00:00Z");
            var spec = new ShopDailyActivity.Spec("green-tea", "周末团", "OLD_BRINGS_NEW", start, start.plusSeconds(3600), 60, 2,
                    List.of(new ShopDailyActivity.Tier(3, new BigDecimal("79.00"), new BigDecimal("75.00"))), null, 14, 1);
            var activity = new ShopDailyActivity("daily-business", "mall", "shop", "external", 1,
                    ShopDailyActivity.Status.ACTIVATING, spec, "双罐", new BigDecimal("100"),
                    "publish-attempt", null, null, start);
            assertTrue(gateway.overlaps("mall", "shop", spec));
            assertTrue(query.get().contains("mallId=mall&merchantId=shop&skuId=green-tea"));
            assertEquals("99881", gateway.open(activity));
            assertTrue(path.get().endsWith("/publish-attempt"));
            assertEquals(14, mapper.readTree(body.get()).path("customerNewDays").intValue());
            assertEquals(1, mapper.readTree(body.get()).path("customerMaxCompletedOrders").intValue());
            assertEquals(0, new BigDecimal("79.00").compareTo(mapper.readTree(body.get())
                    .path("tiers").get(0).path("memberPrice").decimalValue()));
        } finally {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, String result) throws IOException {
        byte[] body = result.getBytes(StandardCharsets.UTF_8);
        try (exchange) {
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }
}
