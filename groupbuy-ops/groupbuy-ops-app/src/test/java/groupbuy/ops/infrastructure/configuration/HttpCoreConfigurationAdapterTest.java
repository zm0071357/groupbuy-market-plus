package groupbuy.ops.infrastructure.configuration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import groupbuy.ops.domain.campaign.CampaignProductPort;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HttpCoreConfigurationAdapterTest {

    private static final String FIXTURE_TOKEN = "local-fixture-credential-no-real-secret";
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules()
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final BlockingQueue<Received> received = new LinkedBlockingQueue<>();
    private final AtomicReference<String> reply = new AtomicReference<>();
    private final AtomicInteger status = new AtomicInteger(200);
    private HttpServer server;
    private HttpCoreConfigurationAdapter adapter;

    @BeforeEach
    void startCore() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::receive);
        server.start();
        adapter = new HttpCoreConfigurationAdapter(mapper,
                "http://127.0.0.1:" + server.getAddress().getPort(), FIXTURE_TOKEN);
    }

    @AfterEach
    void stopCore() {
        server.stop(0);
    }

    @Test
    void publishesCampaignProductUsingTheSubmissionIdentifier() throws Exception {
        reply.set("{\"code\":\"0000\",\"data\":{\"activityId\":22}}");

        assertEquals(22L, adapter.publish(700, campaignProduct()));
        var request = takeRequest();
        assertEquals("PUT", request.method());
        assertEquals("/admin/group-buy/campaign-products/700", request.path());
        var body = request.body();
        assertEquals("mall-1", body.path("mallId").asText());
        assertEquals("shop-1", body.path("merchantId").asText());
        assertEquals("2027-01-01T00:00:00Z", body.path("startTime").asText());
        assertEquals(0, new BigDecimal("9.90").compareTo(body.path("memberPrice").decimalValue()));
    }

    @Test
    void coreBusinessRejectionForDisabledMallIsNotRetriedAsAnOutage() throws Exception {
        reply.set("{\"code\":\"E0043\",\"data\":null}");
        assertEquals(OpsError.CONFLICT, assertThrows(OpsException.class, () ->
                adapter.preview(700, campaignProduct())).getError());
        assertEquals("/admin/group-buy/campaign-products/700/preview", takeRequest().path());
    }

    private CampaignProductPort.Product campaignProduct() {
        return new CampaignProductPort.Product("mall-1", "shop-1", "sku-1", "测试大促",
                Instant.parse("2027-01-01T00:00:00Z"), Instant.parse("2027-01-02T00:00:00Z"),
                3, new BigDecimal("9.90"), 30);
    }

    @Test
    void forwardStableCursorAndMapCoreEnvelope() throws Exception {
        reply.set("""
                {"code":"0000","data":[{"mallId":"mall-1","name":"商户一","enabled":true,"callbackUrl":"https://mall.example/notify"}]}
                """);

        assertEquals("mall-1", adapter.listMalls("known-mall", 21).get(0).mallId());

        var request = takeRequest();
        assertEquals("GET", request.method());
        assertEquals("/admin/group-buy/malls?afterMallId=known-mall&limit=21", request.path());
        assertEquals("Bearer " + FIXTURE_TOKEN, request.authorization());
    }

    @Test
    void onboardingReplayUsesStableRegistrationPathAndReturnsNoCredential() throws Exception {
        reply.set("""
                {"code":"0000","data":{"mallId":"mall-1","token":null}}
                """);
        String registrationId = "d1ce5d52-8225-4030-b2fd-a8201bc365a5";

        var result = adapter.registerMallApplication(registrationId, "mall-1", "试点商城",
                "https://mall.example/notify");

        assertEquals("mall-1", result.mallId());
        assertNull(result.token());
        var request = takeRequest();
        assertEquals("PUT", request.method());
        assertEquals("/admin/group-buy/malls/onboarding/d1ce5d52-8225-4030-b2fd-a8201bc365a5", request.path());
        assertEquals("mall-1", request.body().get("mallId").asText());
    }

    @Test
    void ordinaryProfileWriteCannotSendEnabledField() throws Exception {
        reply.set("""
                {"code":"0000"}
                """);

        adapter.updateMallProfile("mall-1", "已更新", "https://mall.example/notify");

        var request = takeRequest();
        assertEquals("/admin/group-buy/malls/mall-1/profile", request.path());
        assertEquals("PUT", request.method());
        assertEquals("已更新", request.body().get("name").asText());
        assertFalse(request.body().has("enabled"));
    }

    @Test
    void invalidCoreAcknowledgementLeavesOutcomeUnknown() throws InterruptedException {
        reply.set("payload was not JSON");

        assertEquals(OpsError.CORE_WRITE_UNCERTAIN,
                assertThrows(OpsException.class, () -> adapter.rotateMallCredential("mall-1")).getError());
        assertEquals("/admin/group-buy/malls/mall-1/rotate-credential", takeRequest().path());
        assertNull(received.poll());
    }

    @Test
    void neverReplayCredentialRotationEvenWhenCoreSuggestsImmediateRetry() throws InterruptedException {
        reply.set("{}");
        status.set(503);

        assertEquals(OpsError.CORE_WRITE_UNCERTAIN,
                assertThrows(OpsException.class, () -> adapter.rotateMallCredential("mall-1")).getError());
        assertEquals("POST", takeRequest().method());
        assertNull(received.poll());
    }

    @Test
    void forwardAnEmptyDccBlacklistAndReturnStoredValue() throws Exception {
        reply.set("""
                {"code":"0000","data":{"key":"scBlack","value":""}}
                """);

        assertEquals("", adapter.updateParameter("scBlack", "").value());

        var request = takeRequest();
        assertEquals("/admin/group-buy/dcc/config/scBlack", request.path());
        assertEquals("", request.body().get("value").textValue());
    }

    @Test
    void missingAdminCredentialNeverCallsCore() {
        var missing = new HttpCoreConfigurationAdapter(mapper,
                "http://127.0.0.1:" + server.getAddress().getPort(), "");

        assertEquals(OpsError.CORE_UNAVAILABLE,
                assertThrows(OpsException.class, missing::listParameters).getError());
        assertNull(received.poll());
    }

    private Received takeRequest() throws InterruptedException {
        var request = received.poll(2, TimeUnit.SECONDS);
        assertNotNull(request);
        return request;
    }

    private void receive(HttpExchange exchange) throws IOException {
        try (exchange) {
            byte[] body = exchange.getRequestBody().readAllBytes();
            received.add(new Received(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    exchange.getRequestHeaders().getFirst("Authorization"), body.length == 0 ? null : mapper.readTree(body)));
            byte[] response = reply.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            if (status.get() == 503) {
                exchange.getResponseHeaders().set("Retry-After", "0");
            }
            exchange.sendResponseHeaders(status.get(), response.length);
            exchange.getResponseBody().write(response);
        }
    }

    private record Received(String method, String path, String authorization, JsonNode body) {
    }
}
