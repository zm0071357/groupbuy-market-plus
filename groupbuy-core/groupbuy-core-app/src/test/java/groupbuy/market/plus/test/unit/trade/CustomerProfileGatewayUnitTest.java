package groupbuy.market.plus.test.unit.trade;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort.CustomerProfile;
import groupbuy.market.plus.infrastructure.dao.CustomerProfileConfigurationDao;
import groupbuy.market.plus.infrastructure.dao.po.CustomerProfileConfiguration;
import groupbuy.market.plus.infrastructure.gateway.CustomerProfileConfigurationReader;
import groupbuy.market.plus.infrastructure.gateway.CustomerProfileGateway;
import groupbuy.market.plus.test.unit.mapper.MapperTestSupport;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.logging.HttpLoggingInterceptor;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
        assertTrue(new CustomerProfileGateway(new OkHttpClient(), new ObjectMapper(),
                mock(CustomerProfileConfigurationReader.class), "", "")
                .findByUserId("buyer").isEmpty());
    }

    @Test
    public void timesOutInsteadOfReturningAnAssumedCustomerRole() {
        delayMillis = 3000;
        assertTrue(gateway().findByUserId("buyer").isEmpty());
    }

    @Test
    public void sameUserUsesEachMallsEndpointAndBearerSetting() throws Exception {
        String urlA = "https://mall-a.example/profile";
        String urlB = "https://mall-b.example/eligibility=customer";
        String urlC = "https://mall-c.example/profile";
        String tokenA = "a".repeat(32);
        String tokenB = "b".repeat(32);
        byte[] key = new byte[32];
        var dao = mock(CustomerProfileConfigurationDao.class);
        when(dao.find("mall-a")).thenReturn(configured("mall-a", urlA, tokenA, key));
        when(dao.find("mall-b")).thenReturn(configured("mall-b", urlB, tokenB, key));
        byte[] retainedCredential = configured("mall-c", urlC, tokenA, key).credentialCiphertext();
        when(dao.find("mall-c")).thenReturn(new CustomerProfileConfiguration(urlC, retainedCredential, false));
        // 即使数据库误关联了配置，其他商城也无法用该凭证发起请求。
        when(dao.find("mall-copy")).thenReturn(configured("mall-a", urlA, tokenA, key));
        // 仅给其他商城放行的地址不能被当前商城使用。
        when(dao.find("mall-outside")).thenReturn(configured("mall-outside", urlA, tokenB, key));
        var reader = new CustomerProfileConfigurationReader(dao,
                "mall-a=" + urlA + ",mall-b=" + urlB + ",mall-c=" + urlC + ",mall-copy=" + urlA,
                Base64.getEncoder().encodeToString(key));
        List<Request> requests = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        var logging = new HttpLoggingInterceptor(logs::add).setLevel(HttpLoggingInterceptor.Level.BODY);
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(logging)
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    requests.add(request);
                    String body = request.url().host().equals("mall-a.example")
                            ? PROFILE : PROFILE.replace("\"completedOrderCount\":3", "\"completedOrderCount\":4");
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(ResponseBody.create(MediaType.parse("application/json"), body)).build();
                }).build();
        var gateway = new CustomerProfileGateway(client, new ObjectMapper(), reader,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/orders", "legacy-token");

        assertEquals(Long.valueOf(3), gateway.findByMallIdAndUserId("mall-a", "buyer+b").orElseThrow().completedOrderCount());
        assertEquals(Long.valueOf(4), gateway.findByMallIdAndUserId("mall-b", "buyer+b").orElseThrow().completedOrderCount());
        assertEquals(Long.valueOf(4), gateway.findByMallIdAndUserId("mall-c", "buyer+b").orElseThrow().completedOrderCount());
        assertTrue(gateway.findByMallIdAndUserId("mall-unconfigured", "buyer+b").isEmpty());
        assertTrue(gateway.findByMallIdAndUserId("mall-copy", "buyer+b").isEmpty());
        assertTrue(gateway.findByMallIdAndUserId("mall-outside", "buyer+b").isEmpty());

        assertEquals(List.of(urlA + "?userId=buyer%2Bb", urlB + "?userId=buyer%2Bb", urlC + "?userId=buyer%2Bb"),
                requests.stream().map(request -> request.url().toString()).toList());
        assertEquals(List.of("Bearer " + tokenA, "Bearer " + tokenB),
                requests.subList(0, 2).stream().map(request -> request.header("Authorization")).toList());
        assertNull(requests.get(2).header("Authorization"));
        assertTrue(logs.isEmpty());
        assertNull(query);
    }

    @Test
    public void callsApprovedMallEndpointWithNoAuthorizationWhenBearerIsDisabled() {
        String url = "https://mall-a.example/profile";
        var dao = mock(CustomerProfileConfigurationDao.class);
        when(dao.find("mall-a")).thenReturn(new CustomerProfileConfiguration(url, null, false));
        var reader = new CustomerProfileConfigurationReader(dao, "mall-a=" + url, "");
        List<Request> requests = new ArrayList<>();
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            var request = chain.request();
            requests.add(request);
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ResponseBody.create(MediaType.parse("application/json"), PROFILE)).build();
        }).build();

        var gateway = new CustomerProfileGateway(client, new ObjectMapper(), reader, "", "");
        assertEquals(Long.valueOf(3), gateway.findByMallIdAndUserId("mall-a", "buyer").orElseThrow().completedOrderCount());
        assertEquals(1, requests.size());
        assertEquals(url + "?userId=buyer", requests.get(0).url().toString());
        assertNull(requests.get(0).header("Authorization"));
    }

    @Test
    public void doesNotCallMallWhenRequiredCredentialIsMissingOrInvalid() {
        String url = "https://mall-a.example/profile";
        var dao = mock(CustomerProfileConfigurationDao.class);
        when(dao.find("mall-a")).thenReturn(new CustomerProfileConfiguration(url, null, true),
                new CustomerProfileConfiguration(url, new byte[60], true));
        var reader = new CustomerProfileConfigurationReader(dao, "mall-a=" + url,
                Base64.getEncoder().encodeToString(new byte[32]));
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            throw new AssertionError("开启 Bearer 时，无有效凭证的请求不能发出");
        }).build();
        var gateway = new CustomerProfileGateway(client, new ObjectMapper(), reader, "", "");

        assertTrue(gateway.findByMallIdAndUserId("mall-a", "buyer").isEmpty());
        assertTrue(gateway.findByMallIdAndUserId("mall-a", "buyer").isEmpty());
    }

    @Test
    public void readsOptionalMallFieldsIndependentlyAndPreservesEmptyTags() {
        var reader = mock(CustomerProfileConfigurationReader.class);
        when(reader.find("mall")).thenReturn(Optional.of(new CustomerProfileConfigurationReader.Destination(
                okhttp3.HttpUrl.get("http://127.0.0.1:" + server.getAddress().getPort() + "/orders"), "test-token")));
        var gateway = new CustomerProfileGateway(new OkHttpClient(), new ObjectMapper(), reader, "", "");
        response = """
                {"audienceTagIds":["gold-member"],"accountCreatedAt":"invalid"}
                """;
        var profile = gateway.findByMallIdAndUserId("mall", "buyer").orElseThrow();
        assertEquals(List.of("gold-member"), List.copyOf(profile.audienceTagIds()));
        assertNull(profile.accountCreatedAt());
        assertNull(profile.completedOrderCount());

        response = """
                {"audienceTagIds":[],"completedOrderCount":0}
                """;
        profile = gateway.findByMallIdAndUserId("mall", "buyer").orElseThrow();
        assertTrue(profile.audienceTagIds().isEmpty());
        assertEquals(Long.valueOf(0), profile.completedOrderCount());

        response = PROFILE.replace("}", ",\"audienceTagIds\":[1]}");
        profile = gateway.findByMallIdAndUserId("mall", "buyer").orElseThrow();
        assertNull(profile.audienceTagIds());
        assertEquals(Long.valueOf(3), profile.completedOrderCount());
    }

    @Test
    public void acceptsLargerMallTagListsAndKeepsEveryTagForAllMatching() throws Exception {
        var reader = mock(CustomerProfileConfigurationReader.class);
        when(reader.find("mall")).thenReturn(Optional.of(new CustomerProfileConfigurationReader.Destination(
                okhttp3.HttpUrl.get("http://127.0.0.1:" + server.getAddress().getPort() + "/orders"), "test-token")));
        ObjectMapper mapper = new ObjectMapper();
        var gateway = new CustomerProfileGateway(new OkHttpClient(), mapper, reader, "", "");
        var tagIds = java.util.stream.IntStream.range(0, 100)
                .mapToObj(i -> "tag-" + "x".repeat(57) + String.format(java.util.Locale.ROOT, "%03d", i))
                .toList();
        response = mapper.writeValueAsString(Map.of("audienceTagIds", tagIds));
        assertTrue(response.getBytes(StandardCharsets.UTF_8).length > 4096);

        var profile = gateway.findByMallIdAndUserId("mall", "buyer").orElseThrow();
        assertEquals(new java.util.HashSet<>(tagIds), profile.audienceTagIds());
        var assessment = new groupbuy.market.plus.domain.trade.service.lock.CustomerEligibilityService.Assessment(
                profile, Instant.parse("2026-12-23T00:00:00Z"));
        assertNull(assessment.audienceRejection(tagIds, "ALL"));

        response = mapper.writeValueAsString(Map.of("audienceTagIds", tagIds, "padding", " ".repeat(512 * 1024)));
        assertTrue(gateway.findByMallIdAndUserId("mall", "buyer").isEmpty());
    }

    @Test
    public void configurationLookupBindsExactlyOneMall() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/customer_profile_configuration_mapper.xml");
        String select = CustomerProfileConfigurationDao.class.getName() + ".find";
        var parameters = Map.of("mallId", "mall-a");
        String sql = MapperTestSupport.sql(configuration, select, parameters);
        assertTrue(sql.contains("LEFT JOIN ops_mall_bearer_policy"));
        assertTrue(sql.contains("p.mall_id = c.mall_id"));
        assertTrue(sql.contains("c.bearer_enabled = 1 OR p.global_enabled = 1"));
        assertTrue(sql.contains("WHERE c.mall_id = ?"));
        assertEquals("mallId",
                configuration.getMappedStatement(select).getBoundSql(parameters).getParameterMappings().get(0).getProperty());
    }

    private CustomerProfileConfiguration configured(String mallId, String url, String token, byte[] key)
            throws Exception {
        byte[] nonce = new byte[12];
        new java.security.SecureRandom().nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(("mall-customer-profile\n" + mallId + "\n" + url).getBytes(StandardCharsets.UTF_8));
        byte[] ciphertext = cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
        return new CustomerProfileConfiguration(url, ByteBuffer.allocate(nonce.length + ciphertext.length)
                .put(nonce).put(ciphertext).array(), true);
    }

    private CustomerProfileGateway gateway() {
        return new CustomerProfileGateway(new OkHttpClient(), new ObjectMapper(),
                mock(CustomerProfileConfigurationReader.class), "http://127.0.0.1:" + server.getAddress().getPort() + "/orders", "test-token");
    }
}
