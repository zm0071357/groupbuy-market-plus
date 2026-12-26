package groupbuy.sdk.client;

import com.sun.net.httpserver.HttpServer;
import groupbuy.sdk.client.http.ApacheHttpTransport;
import groupbuy.sdk.client.http.HttpRequest;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** 使用本机测试端点验证传输只尝试一次且不会跟随跳转。 */
class TransportPolicyTest {
    @Test void neverRedirectOrReplayPost() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger calls = new AtomicInteger();
        server.createContext("/", e -> {
            calls.incrementAndGet();
            e.getResponseHeaders().set("Location", "/other");
            e.getResponseHeaders().set("Retry-After", "0");
            e.sendResponseHeaders("/redirect".equals(e.getRequestURI().getPath()) ? 307 : 503, -1);
            e.close();
        });
        server.start();
        try (ApacheHttpTransport http = new ApacheHttpTransport()) {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            assertEquals(307, http.execute(new HttpRequest("POST", URI.create(base + "/redirect"), "test", new byte[0], 3000)).getStatus());
            assertEquals(503, http.execute(new HttpRequest("POST", URI.create(base), "test", new byte[0], 3000)).getStatus());
            assertEquals(2, calls.get());
        } finally {
            server.stop(0);
        }
    }
}
