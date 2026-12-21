package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoreShopIdentityGatewayTest {
    @Test
    void passesTheExactMallShopIdsInWorkspaceQueryAndStatisticsRequest() throws IOException {
        var mapper = new ObjectMapper();
        var workspaceUri = new AtomicReference<URI>();
        var statsMethod = new AtomicReference<String>();
        var statsBody = new AtomicReference<JsonNode>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String workspacePath = "/internal/ops/v1/shop-workspace/malls/mall-a/activities";
        server.createContext(workspacePath, exchange -> {
            workspaceUri.set(exchange.getRequestURI());
            respond(exchange, "{\"code\":\"0000\",\"data\":{\"items\":[],\"page\":1,\"size\":20,\"hasMore\":false}}");
        });
        server.createContext("/internal/ops/v1/operations/mall-a/shop-counts", exchange -> {
            statsMethod.set(exchange.getRequestMethod());
            statsBody.set(mapper.readTree(exchange.getRequestBody()));
            respond(exchange, "{\"code\":\"0000\",\"data\":[]}");
        });

        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            String token = "a".repeat(32);
            String shopId = "青禾/分店,一号#一+一&一";
            new CoreShopWorkspaceGateway(base, token, mapper).activities("mall-a", shopId, 1, 20);
            assertEquals(workspacePath, workspaceUri.get().getPath());
            assertEquals("merchantId=" + shopId + "&page=1&size=20", workspaceUri.get().getQuery());

            var shopIds = List.of(shopId, "shop-a");
            new CoreOperationsWorkbenchGateway(base, token, mapper).shopCounts("mall-a", shopIds);
            assertEquals("POST", statsMethod.get());
            assertEquals(mapper.valueToTree(shopIds), statsBody.get());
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
