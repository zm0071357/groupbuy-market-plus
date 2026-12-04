package groupbuy.market.plus.test.unit.trade;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort.CustomerProfile;
import groupbuy.market.plus.infrastructure.gateway.CustomerProfileGateway;
import okhttp3.OkHttpClient;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import static org.junit.Assert.*;

/** 验证商城查询契约、超时与不可信响应的处理。 */
public class CustomerProfileGatewayUnitTest {
    private static final String PROFILE = """
            {"accountCreatedAt":"2026-11-30T18:00:00+08:00","completedOrderCount":3}
            """;
    private HttpServer server;
    private int status = 200;
    private String response = PROFILE;
    private volatile String query;
    private volatile String authorization;
    private volatile long delayMillis;

    @Before
    public void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/orders", exchange -> {
            try {
                query = exchange.getRequestURI().getRawQuery();
                authorization = exchange.getRequestHeaders().getFirst("Authorization");
                if (delayMillis > 0) {
                    Thread.sleep(delayMillis);
                }
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();
    }

    @After
    public void stopServer() {
        server.stop(0);
    }

    @Test
    public void passesOnlyPlatformUserAndReadsAccountCreationAndCompletedCount() {
        assertEquals(Optional.of(new CustomerProfile(Instant.parse("2026-11-30T10:00:00Z"), 3)),
                gateway().findByUserId("buyer+b"));
        assertEquals("userId=buyer%2Bb", query);
        assertEquals("Bearer test-token", authorization);
    }

    @Test
    public void rejectsMalformedAndFailedResponses() {
        CustomerProfileGateway gateway = gateway();
        for (String value : new String[]{"-1", "5.5", "\"5\"", "null", "9223372036854775808"}) {
            response = PROFILE.replace("\"completedOrderCount\":3", "\"completedOrderCount\":" + value);
            assertTrue(gateway.findByUserId("buyer").isEmpty());
        }
        for (String value : new String[]{"{}", "{\"orderCount\":3}",
                PROFILE.replace("2026-11-30T18:00:00+08:00", "2026-11-30T18:00:00"),
                "{\"accountCreatedAt\":\"2026-11-30T10:00:00Z\"}"}) {
            response = value;
            assertTrue(gateway.findByUserId("buyer").isEmpty());
        }
        status = 503;
        response = PROFILE;
        assertTrue(gateway.findByUserId("buyer").isEmpty());
        assertTrue(new CustomerProfileGateway(new OkHttpClient(), new ObjectMapper(), "", "")
                .findByUserId("buyer").isEmpty());
    }

    @Test
    public void timesOutInsteadOfReturningAnAssumedCustomerRole() {
        delayMillis = 3000;
        assertTrue(gateway().findByUserId("buyer").isEmpty());
    }

    private CustomerProfileGateway gateway() {
        return new CustomerProfileGateway(new OkHttpClient(), new ObjectMapper(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/orders", "test-token");
    }
}
