package groupbuy.market.plus.test.unit.mall;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import groupbuy.market.plus.domain.mall.model.valobj.ShopSsoLaunchVO;
import groupbuy.market.plus.infrastructure.gateway.ShopSsoLaunchGateway;
import okhttp3.OkHttpClient;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** 验证新跳转入口到运营服务的 HTTP 边界。 */
public class ShopSsoLaunchGatewayUnitTest {
    private static final String SERVICE_TOKEN = "test-only-shop-intake-service-token";
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicReference<JsonNode> forwarded = new AtomicReference<>();
    private final AtomicReference<String> mallId = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private int status;
    private String body;
    private HttpServer server;
    private ShopSsoLaunchGateway gateway;

    @Before
    public void startLocalServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/merchant/v1/shop-sso/launches", exchange -> {
            try {
                forwarded.set(mapper.readTree(exchange.getRequestBody()));
                mallId.set(exchange.getRequestHeaders().getFirst("X-Mall-Id"));
                auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
                byte[] response = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, response.length);
                exchange.getResponseBody().write(response);
            } finally {
                exchange.close();
            }
        });
        server.start();
        gateway = new ShopSsoLaunchGateway(new OkHttpClient(), mapper,
                "http://127.0.0.1:" + server.getAddress().getPort(), SERVICE_TOKEN);
    }

    @After
    public void stopLocalServer() {
        server.stop(0);
    }

    @Test
    public void forwardsTrustedMallAndKeepsCreatedResult() {
        status = 201;
        body = "{\"code\":\"0000\",\"info\":\"成功\",\"data\":{\"launchUrl\":\"https://shop.example.com/shop-workspace#launchCode=x\",\"expiresInSeconds\":60}}";

        var result = gateway.launch("mall-a", request());

        assertEquals(201, result.status());
        assertEquals("0000", result.code());
        assertEquals(60, result.launch().expiresInSeconds());
        assertEquals("mall-a", mallId.get());
        assertEquals("Bearer " + SERVICE_TOKEN, auth.get());
        assertEquals("shop-1", forwarded.get().path("externalShopId").textValue());
        assertEquals("operator-1", forwarded.get().path("operatorId").textValue());
        assertEquals("mall-session", forwarded.get().path("mallSessionId").textValue());
    }

    @Test
    public void forwardsExplicitMallScopeWithoutAShop() {
        status = 201;
        body = "{\"code\":\"0000\",\"info\":\"成功\",\"data\":{\"launchUrl\":\"https://shop.example.com/workspace/mall#launchCode=x\",\"expiresInSeconds\":60}}";
        var result = gateway.launch("mall-a",
                new ShopSsoLaunchVO.Request(null, "operator-1", "mall-session", "MALL_OPERATIONS"));
        assertEquals(201, result.status());
        assertEquals("MALL_OPERATIONS", forwarded.get().path("scope").textValue());
        assertNull(forwarded.get().path("externalShopId").textValue());
    }

    @Test
    public void differentiatesLoginFailureFromInternalAuthenticationFailure() {
        status = 401;
        body = "{\"code\":\"MALL_LOGIN_INVALID\",\"info\":\"商城登录已失效\",\"data\":null}";
        assertEquals("MALL_LOGIN_INVALID", gateway.launch("mall-a", request()).code());

        body = "{\"code\":\"E2002\",\"info\":\"内网认证失败\",\"data\":null}";
        var result = gateway.launch("mall-a", request());
        assertEquals(503, result.status());
        assertEquals("SHOP_WORKSPACE_UNAVAILABLE", result.code());
        assertNull(result.launch());
    }

    private static ShopSsoLaunchVO.Request request() {
        return new ShopSsoLaunchVO.Request("shop-1", "operator-1", "mall-session");
    }
}
