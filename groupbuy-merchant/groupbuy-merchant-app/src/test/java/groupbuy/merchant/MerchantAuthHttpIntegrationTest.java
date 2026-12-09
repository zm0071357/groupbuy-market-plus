package groupbuy.merchant;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.merchant.infrastructure.redis.MerchantRedisKeys;
import groupbuy.merchant.infrastructure.redis.MerchantSessionStore;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:merchant_auth;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "groupbuy.merchant.registration.hmac-key=test-only-registration-signing-key",
        "groupbuy.merchant.registration.mail-from=registration@example.com",
        "groupbuy.merchant.registration.cooldown-seconds=1",
        "groupbuy.merchant.registration.ip-hourly-limit=5"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "GROUPBUY_MERCHANT_TEST_REDIS_ADDRESS", matches = "redis[s]?://.+")
class MerchantAuthHttpIntegrationTest {

    private static final String AUTH = "/merchant/api/v1/auth";
    private static final String ONBOARDING = "/merchant/api/v1/onboarding/applications";
    private static final String PASSWORD = "A-good-password-2026";
    private static final Pattern EMAIL_CODE = Pattern.compile("<div[^>]*>([0-9]{6})</div>");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RedissonClient redis;
    @MockitoBean
    private JavaMailSender mail;
    @MockitoSpyBean
    private MerchantSessionStore sessions;

    private final LinkedBlockingQueue<MimeMessage> delivered = new LinkedBlockingQueue<>();
    private final String remoteAddress = "2001:db8:" + UUID.randomUUID().toString().substring(0, 4)
            + ":" + UUID.randomUUID().toString().substring(0, 4) + "::1";

    @DynamicPropertySource
    static void redisAddress(DynamicPropertyRegistry registry) {
        registry.add("groupbuy.merchant.redis.address", () -> System.getenv("GROUPBUY_MERCHANT_TEST_REDIS_ADDRESS"));
    }

    @BeforeEach
    void setup() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS merchant_account (
                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    email VARCHAR(254) NOT NULL UNIQUE,
                    password_hash VARCHAR(72) NOT NULL,
                    role VARCHAR(32) NOT NULL,
                    enabled BOOLEAN NOT NULL
                )
                """);
        when(mail.createMimeMessage()).thenAnswer(ignored -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(call -> {
            delivered.add(call.getArgument(0));
            return null;
        }).when(mail).send(any(MimeMessage.class));
    }

    @Test
    void verifiedMailboxCreatesDeveloperSessionAndLogoutRevokesIt() throws Exception {
        String email = email();
        String code = sendAndReadCode(" " + email.toUpperCase(Locale.ROOT) + " ");
        String token = token(register(email, code)
                .andExpect(jsonPath("$.data.user.email").value(email))
                .andExpect(jsonPath("$.data.user.role").value("MALL_DEVELOPER"))
                .andExpect(jsonPath("$.data.user.landingPath").value("/onboarding")));
        String hash = jdbc.queryForObject("SELECT password_hash FROM merchant_account WHERE email = ?", String.class, email);
        assertThat(hash).isNotEqualTo(PASSWORD);
        assertThat(new BCryptPasswordEncoder().matches(PASSWORD, hash)).isTrue();

        mvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(email));
        mvc.perform(post(AUTH + "/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
        register(email, code).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
    }

    @Test
    void accountRemainsUsableAfterAutomaticSessionIssuingFails() throws Exception {
        String email = email();
        String code = sendAndReadCode(email);
        doThrow(new IllegalStateException("test session failure")).doCallRealMethod()
                .when(sessions).save(anyString(), anyLong(), any(Duration.class));
        register(email, code).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E2012"));

        token(login(email).andExpect(jsonPath("$.data.user.email").value(email)));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM merchant_account WHERE email = ?", Integer.class, email))
                .isEqualTo(1);
    }

    @Test
    void fifthIncorrectAttemptMakesCurrentCodeUnusable() throws Exception {
        String email = email();
        String code = sendAndReadCode(email);
        String incorrect = code.equals("000000") ? "999999" : "000000";
        for (int attempt = 0; attempt < 5; attempt++) {
            register(email, incorrect).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
        }
        register(email, code).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM merchant_account WHERE email = ?", Integer.class, email))
                .isZero();
    }

    @Test
    void cooldownLimitsConcurrentSendsAndResendInvalidatesPreviousCode() throws Exception {
        String email = email();
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<Void> first = requestCodeAsync(email, start);
        CompletableFuture<Void> second = requestCodeAsync(email, start);
        start.countDown();
        CompletableFuture.allOf(first, second).get(6, TimeUnit.SECONDS);
        String initial = readCode();
        assertThat(delivered.poll(300, TimeUnit.MILLISECONDS)).isNull();

        var cooldown = redis.getBucket(registrationPrefix(email) + "cooldown");
        await().atMost(Duration.ofSeconds(3)).until(() -> !cooldown.isExists());
        String replacement = sendAndReadCode(email);
        if (replacement.equals(initial)) {
            await().atMost(Duration.ofSeconds(3)).until(() -> !cooldown.isExists());
            replacement = sendAndReadCode(email);
        }
        assertThat(replacement).isNotEqualTo(initial);
        register(email, initial).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
        register(email, replacement).andExpect(status().isOk());
    }

    @Test
    void differentMailboxesCanReceiveMailUntilTheirSharedIpQuotaIsReached() throws Exception {
        for (int request = 0; request < 5; request++) {
            String email = email();
            requestCode(email);
            MimeMessage message = delivered.poll(5, TimeUnit.SECONDS);
            assertThat(message).isNotNull();
            assertThat(message.getAllRecipients()).singleElement()
                    .satisfies(recipient -> assertThat(recipient.toString()).isEqualTo(email));
        }

        String blocked = email();
        requestCode(blocked);
        assertThat(delivered.poll(300, TimeUnit.MILLISECONDS)).isNull();
        assertThat(redis.getMap(registrationPrefix(blocked) + "code").isExists()).isFalse();
    }

    @Test
    void expiredCodeCannotRegister() throws Exception {
        String email = email();
        String code = sendAndReadCode(email);
        var key = redis.getMap(registrationPrefix(email) + "code");
        assertThat(key.remainTimeToLive()).isBetween(1L, Duration.ofMinutes(15).toMillis());
        key.expire(Duration.ofMillis(5));
        await().atMost(Duration.ofSeconds(3)).until(() -> !key.isExists());
        register(email, code).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
    }

    @Test
    void failedMailDeliveryClearsOnlyItsCodeAndAllowsNewRequest() throws Exception {
        String email = email();
        CountDownLatch failed = new CountDownLatch(1);
        doAnswer(ignored -> {
            failed.countDown();
            throw new MailSendException("test delivery failure");
        }).doAnswer(call -> {
            delivered.add(call.getArgument(0));
            return null;
        }).when(mail).send(any(MimeMessage.class));
        requestCode(email);
        assertThat(failed.await(3, TimeUnit.SECONDS)).isTrue();
        await().atMost(Duration.ofSeconds(3)).until(() -> !redis.getMap(registrationPrefix(email) + "code").isExists());
        register(email, sendAndReadCode(email)).andExpect(status().isOk());
    }

    @Test
    void concurrentRegistrationCanCreateOnlyOneAccount() throws Exception {
        String email = email();
        String code = sendAndReadCode(email);
        CompletableFuture<Integer> first = registerAsync(email, code);
        CompletableFuture<Integer> second = registerAsync(email, code);
        assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(200, 400);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM merchant_account WHERE email = ?", Integer.class, email))
                .isEqualTo(1);
    }

    @Test
    void issuedMerchantCanLogInAndCannotReadMallOnboarding() throws Exception {
        String email = email();
        String hash = new BCryptPasswordEncoder().encode(PASSWORD);
        jdbc.update("INSERT INTO merchant_account (email, password_hash, role, enabled) VALUES (?, ?, ?, true)",
                email, hash, "MERCHANT");
        String token = token(login(email).andExpect(jsonPath("$.data.user.role").value("MERCHANT")));
        mvc.perform(get(ONBOARDING).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("E2003"));
        mvc.perform(post(ONBOARDING).contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
    }

    private static String email() {
        return UUID.randomUUID() + "+store@example.com";
    }

    private static String registrationPrefix(String email) {
        return "merchant:registration:{" + MerchantRedisKeys.digest(email) + "}:";
    }

    private String sendAndReadCode(String email) throws Exception {
        requestCode(email);
        return readCode();
    }

    private String readCode() throws Exception {
        MimeMessage message = delivered.poll(5, TimeUnit.SECONDS);
        assertThat(message).isNotNull();
        assertThat(message.getSubject()).isEqualTo("团一团商家平台账号注册验证码");
        String html = (String) message.getContent();
        assertThat(html).contains("#B84624", "#FFF5ED", "#2C221E", "15 分钟", "团一团商家平台");
        var match = EMAIL_CODE.matcher(html);
        assertThat(match.find()).isTrue();
        return match.group(1);
    }

    private void requestCode(String email) throws Exception {
        jsonPost("/registration-code", Map.of("email", email))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.retryAfterSeconds").value(1));
    }

    private CompletableFuture<Void> requestCodeAsync(String email, CountDownLatch start) {
        return CompletableFuture.runAsync(() -> {
            try {
                if (!start.await(3, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("未到达并行发码起点");
                }
                requestCode(email);
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        });
    }

    private ResultActions register(String email, String code) throws Exception {
        return jsonPost("/register", Map.of("email", email, "verificationCode", code, "password", PASSWORD));
    }

    private CompletableFuture<Integer> registerAsync(String email, String code) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return register(email, code).andReturn().getResponse().getStatus();
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        });
    }

    private ResultActions login(String email) throws Exception {
        return jsonPost("/login", Map.of("email", email, "password", PASSWORD));
    }

    private String token(ResultActions call) throws Exception {
        String body = call.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = json.readTree(body).at("/data/token").asText();
        assertThat(token).hasSize(43);
        return token;
    }

    private ResultActions jsonPost(String route, Map<String, String> request) throws Exception {
        return mvc.perform(post(AUTH + route).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request)).with(mockRequest -> {
                    mockRequest.setRemoteAddr(remoteAddress);
                    return mockRequest;
                }));
    }
}
