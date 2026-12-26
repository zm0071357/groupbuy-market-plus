package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/** 用本地 HTTP 服务核对 OPS 传递的商城范围、操作人、预期版本和错误映射。 */
class CoreWebhookKeyGatewayTest {
    @Test
    void externalScopeAndRevisionArePreservedAcrossHttp() throws Exception {
        var mapper = new ObjectMapper();
        var requests = Collections.synchronizedList(new ArrayList<String>());
        var key = Base64.getEncoder().encodeToString(new byte[32]);
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String endpoint = "/admin/group-buy/malls/test-a/webhook-key";
        server.createContext(endpoint, exchange -> {
            var path = exchange.getRequestURI().getPath().substring(endpoint.length());
            var body = mapper.readTree(exchange.getRequestBody());
            requests.add(exchange.getRequestHeaders().getFirst("X-Ops-Mall-Scope") + " " + exchange.getRequestMethod()
                    + path + " " + body.path("accountId").asLong() + " " + body.path("revision").asInt());
            String json = switch (path) {
                case "" -> """
                        {"code":"0000","data":{"mallId":"test-a","revision":2,"activeVersion":1,"pending":false,"legacy":false,"ready":true,"changedAt":"2026-12-26T10:00:00Z"}}
                        """;
                case "/generate" -> """
                        {"code":"0000","data":{"mallId":"test-a","version":3,"secret":"%s"}}
                        """.formatted(key);
                default -> "{\"code\":\"E0061\"}";
            };
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (var output = exchange.getResponseBody()) { output.write(bytes); }
        });
        server.start();
        try {
            var gateway = new CoreMallRegistrationGatewayService("http://127.0.0.1:" + server.getAddress().getPort(), "T".repeat(32));
            ReflectionTestUtils.setField(gateway, "mapper", mapper);
            var status = gateway.webhookStatus("test-a");
            assertEquals(1, status.activeVersion());
            assertEquals("2026-12-26T10:00:00Z", status.changedAt());
            var generated = gateway.generateWebhook("test-a", 12, 2);
            assertEquals(key, generated.secret());
            assertFalse(generated.toString().contains(key));
            var failure = assertThrows(OpsException.class, () -> gateway.activateWebhook("test-a", 13, 3));
            assertEquals(OpsErrorCodeEnum.CONFLICT, failure.getError());
            assertEquals(java.util.List.of("EXTERNAL GET 0 0", "EXTERNAL POST/generate 12 2",
                    "EXTERNAL POST/activate 13 3"), requests);
        } finally {
            server.stop(0);
        }
    }
}
