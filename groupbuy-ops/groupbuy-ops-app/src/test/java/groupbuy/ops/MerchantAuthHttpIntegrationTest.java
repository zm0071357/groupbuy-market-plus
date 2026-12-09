package groupbuy.ops;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.account.adapter.port.IMerchantSessionPort;
import groupbuy.ops.domain.account.service.MerchantUsernameGenerator;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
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
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/migration/2026-12-04-1-ops-system.sql,"
                + "classpath:db/migration/2026-12-09-1-platform-login-identity.sql,"
                + "classpath:db/migration/2026-12-04-2-ops-parameter-config.sql,"
                + "classpath:db/migration/2026-12-07-3-ops-platform-permissions.sql",
        "groupbuy.merchant.enabled=true",
        "groupbuy.ops.bootstrap.username=mail-auth-operator",
        "groupbuy.ops.bootstrap.password=operator-auth-test-only",
        "groupbuy.merchant.registration.hmac-key=test-only-registration-signing-key",
        "groupbuy.merchant.registration.mail-from=registration@example.com",
        "groupbuy.merchant.registration.cooldown-seconds=1",
        "groupbuy.merchant.registration.ip-hourly-limit=5"
})
@AutoConfigureMockMvc
@Import(MerchantAuthHttpIntegrationTest.InMemoryOpsSessions.class)
@EnabledIfEnvironmentVariable(named = "GROUPBUY_MERCHANT_TEST_REDIS_ADDRESS", matches = "redis[s]?://.+")
class MerchantAuthHttpIntegrationTest {

    private static final String PLATFORM_AUTH = "/platform/api/v1/auth";
    private static final String OPS_AUTH = "/ops/api/v1/auth";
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
    private IMerchantSessionPort sessions;
    @MockitoSpyBean
    private MerchantUsernameGenerator usernames;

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
                .when(sessions).issue(anyLong());
        var registered = register(email, code).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E2012"));
        String username = json.readTree(registered.andReturn().getResponse().getContentAsByteArray()).at("/data/username").asText();
        assertThat(username).matches("[0-9]{8}");
        token(jsonPostAbsolute(PLATFORM_AUTH + "/login", Map.of("username", username, "password", PASSWORD), null));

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

    @Test
    void merchantUsernameCollisionRetriesAndWelcomeOnlyContainsTheAssignedUsername() throws Exception {
        jdbc.update("INSERT INTO platform_login_identity (account_type, account_id, username) VALUES ('OPERATOR', 9876, '00000001')");
        when(usernames.next()).thenReturn("00000001", "00000127");
        String email = email();
        var registered = register(email, sendAndReadCode(email))
                .andExpect(jsonPath("$.data.username").value("00000127"))
                .andExpect(jsonPath("$.data.user.username").value("00000127"));
        token(registered);
        MimeMessage welcome = delivered.poll(5, TimeUnit.SECONDS);
        assertThat(welcome).isNotNull();
        assertThat(welcome.getContent()).isEqualTo("用户名为 00000127");

        String merchantToken = token(jsonPostAbsolute(PLATFORM_AUTH + "/login",
                Map.of("username", "00000127", "password", PASSWORD), null)
                .andExpect(jsonPath("$.data.accountType").value("MERCHANT")));
        mvc.perform(get(OPS_AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + merchantToken))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E1002"));
        jsonPostAbsolute(PLATFORM_AUTH + "/login", Map.of("username", "00000127", "password", "wrong-pass"), null)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.info").value("用户名或密码错误"));
        jsonPostAbsolute(PLATFORM_AUTH + "/login", Map.of("username", "unknown-user", "password", "wrong-pass"), null)
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.info").value("用户名或密码错误"));
    }

    @Test
    void registrationNoticeCanBeRetriedWithTheSameUsernameWhenDeliveryFails() throws Exception {
        String email = email();
        String code = sendAndReadCode(email);
        var failed = new CountDownLatch(1);
        doAnswer(ignored -> {
            failed.countDown();
            throw new MailSendException("test welcome failure");
        }).doAnswer(call -> {
            delivered.add(call.getArgument(0));
            return null;
        }).when(mail).send(any(MimeMessage.class));
        String username = json.readTree(register(email, code).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray()).at("/data/username").asText();
        assertThat(failed.await(5, TimeUnit.SECONDS)).isTrue();
        jsonPost("/registration-notice", Map.of("email", email, "password", PASSWORD))
                .andExpect(status().isOk());
        MimeMessage welcome = delivered.poll(5, TimeUnit.SECONDS);
        assertThat(welcome).isNotNull();
        assertThat(welcome.getContent()).isEqualTo("用户名为 " + username);
    }

    @Test
    void operatorBindingAndLoginUseDifferentCodesAndKeepAuthorization() throws Exception {
        String operatorToken = operatorLogin();
        String address = email();
        String registrationCode = sendAndReadCode(address);
        jsonPostAbsolute(OPS_AUTH + "/email/code", Map.of("email", address), operatorToken)
                .andExpect(status().isOk());
        String binding = readCode("团一团开放平台绑定邮箱验证码");
        if (!registrationCode.equals(binding)) {
            jsonPostAbsolute(OPS_AUTH + "/email/bind", Map.of("email", address, "code", registrationCode), operatorToken)
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
        }
        jsonPostAbsolute(OPS_AUTH + "/email/bind", Map.of("email", address, "code", binding), operatorToken)
                .andExpect(status().isOk());
        mvc.perform(get(OPS_AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + operatorToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.email").value(address));
        register(address, registrationCode).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E2011"));

        jsonPostAbsolute(PLATFORM_AUTH + "/login-by-email", Map.of("email", address, "code", binding), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
        jsonPostAbsolute(PLATFORM_AUTH + "/login-code", Map.of("email", address), null).andExpect(status().isOk());
        String loginCode = readCode("团一团开放平台登录验证码");
        var login = jsonPostAbsolute(PLATFORM_AUTH + "/login-by-email", Map.of("email", address, "code", loginCode), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.accountType").value("OPERATOR"))
                .andExpect(jsonPath("$.data.username").value("mail-auth-operator"));
        String emailToken = responseToken(login);
        mvc.perform(get(OPS_AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + emailToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.roles[0]").value("SUPER_ADMIN"));
        mvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + emailToken))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E2002"));
        jsonPostAbsolute(PLATFORM_AUTH + "/login-by-email", Map.of("email", address, "code", loginCode), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E2010"));
    }

    @Test
    void concurrentOperatorBindingAndMerchantRegistrationCanAssignAnEmailOnlyOnce() throws Exception {
        String admin = operatorLogin();
        mvc.perform(post("/ops/api/v1/system/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"username":"mail-race-operator","password":"operator-auth-test-only",
                                 "displayName":"Email race","roles":["OPERATOR"]}
                                """))
                .andExpect(status().isOk());
        String operator = responseToken(jsonPostAbsolute(PLATFORM_AUTH + "/login",
                Map.of("username", "mail-race-operator", "password", "operator-auth-test-only"), null));
        String address = email();
        String registration = sendAndReadCode(address);
        jsonPostAbsolute(OPS_AUTH + "/email/code", Map.of("email", address), operator).andExpect(status().isOk());
        String binding = readCode("团一团开放平台绑定邮箱验证码");

        var start = new CountDownLatch(1);
        var merchant = CompletableFuture.supplyAsync(() -> {
            try {
                assertThat(start.await(3, TimeUnit.SECONDS)).isTrue();
                return register(address, registration).andReturn().getResponse().getStatus();
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        });
        var operation = CompletableFuture.supplyAsync(() -> {
            try {
                assertThat(start.await(3, TimeUnit.SECONDS)).isTrue();
                return jsonPostAbsolute(OPS_AUTH + "/email/bind", Map.of("email", address, "code", binding), operator)
                        .andReturn().getResponse().getStatus();
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        });
        start.countDown();
        int registrationStatus = merchant.get(10, TimeUnit.SECONDS);
        assertThat(List.of(registrationStatus, operation.get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrder(200, 409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM platform_login_identity WHERE verified_email = ?",
                Integer.class, address)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM merchant_account WHERE email = ?",
                Integer.class, address)).isEqualTo(registrationStatus == 200 ? 1 : 0);
    }

    @Test
    void oldRegistrationCodeWithOriginalKeyAndDigestCanStillBeConsumed() throws Exception {
        String email = email();
        String version = UUID.randomUUID().toString();
        String code = "029481";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-only-registration-signing-key".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] signed = mac.doFinal(("merchant-registration\n" + email + "\n" + version + "\n" + code)
                .getBytes(StandardCharsets.UTF_8));
        var legacy = redis.<String, String>getMap(registrationPrefix(email) + "code", StringCodec.INSTANCE);
        legacy.putAll(Map.of("version", version, "digest", HexFormat.of().formatHex(signed), "wrong", "0"));
        legacy.expire(Duration.ofMinutes(3));
        token(register(email, code));
        assertThat(legacy.isExists()).isFalse();
    }

    @Test
    void keepsPreviouslyIssuedMerchantSessionsReadable() throws Exception {
        String email = email();
        jdbc.update("INSERT INTO merchant_account (id, email, password_hash, role, enabled) VALUES (?, ?, ?, ?, true)",
                2147483190L, email, "old-hash-fixture", "MALL_DEVELOPER");
        jdbc.update("INSERT INTO platform_login_identity (account_type, account_id, username, verified_email) "
                + "VALUES ('MERCHANT', ?, ?, ?)", 2147483190L, "09543527", email);
        String oldToken = UUID.randomUUID().toString().replace("-", "") + "x".repeat(11);
        redis.getBucket("merchant:session:" + legacyKeyDigest(oldToken), StringCodec.INSTANCE)
                .set("2147483190", Duration.ofMinutes(2));
        mvc.perform(get(AUTH + "/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.username").value("09543527"));
    }

    @Test
    void verifiedHistoricalMerchantCanUseEmailLoginWithoutChangingItsPassword() throws Exception {
        String email = email();
        long id = 2147483191L;
        String hash = new BCryptPasswordEncoder().encode(PASSWORD);
        jdbc.update("INSERT INTO merchant_account (id, email, password_hash, role, enabled) VALUES (?, ?, ?, ?, true)",
                id, email, hash, "MALL_DEVELOPER");
        jdbc.update("INSERT INTO platform_login_identity (account_type, account_id, username, verified_email) "
                + "VALUES ('MERCHANT', ?, ?, ?)", id, "09543528", email);
        jsonPostAbsolute(PLATFORM_AUTH + "/login-code", Map.of("email", email), null).andExpect(status().isOk());
        String code = readCode("团一团开放平台登录验证码");
        token(jsonPostAbsolute(PLATFORM_AUTH + "/login-by-email", Map.of("email", email, "code", code), null)
                .andExpect(jsonPath("$.data.accountType").value("MERCHANT"))
                .andExpect(jsonPath("$.data.username").value("09543528")));
        token(login(email));
        assertThat(jdbc.queryForObject("SELECT password_hash FROM merchant_account WHERE id = ?", String.class, id))
                .isEqualTo(hash);
    }

    private String operatorLogin() throws Exception {
        return responseToken(jsonPostAbsolute(PLATFORM_AUTH + "/login",
                Map.of("username", "mail-auth-operator", "password", "operator-auth-test-only"), null));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class InMemoryOpsSessions {
        @Bean
        @Primary
        SaTokenDao testSessionStore() {
            return new SaTokenDaoDefaultImpl();
        }
    }

    private static String email() {
        return UUID.randomUUID() + "+store@example.com";
    }

    private static String registrationPrefix(String email) {
        return "merchant:registration:{" + legacyKeyDigest(email) + "}:";
    }

    private static String legacyKeyDigest(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new AssertionError(unavailable);
        }
    }

    private String sendAndReadCode(String email) throws Exception {
        requestCode(email);
        return readCode();
    }

    private String readCode() throws Exception {
        return readCode("团一团开放平台注册账号验证码");
    }

    private String readCode(String subject) throws Exception {
        MimeMessage message = delivered.poll(5, TimeUnit.SECONDS);
        assertThat(message).isNotNull();
        assertThat(message.getSubject()).isEqualTo(subject);
        String html = (String) message.getContent();
        assertThat(html).contains("#B84624", "#FFF5ED", "#2C221E", "15 分钟", "团一团开放平台");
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
        String token = responseToken(call);
        assertThat(token).hasSize(43);
        return token;
    }

    private String responseToken(ResultActions call) throws Exception {
        byte[] body = call.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        return json.readTree(body).at("/data/token").asText();
    }

    private ResultActions jsonPost(String route, Map<String, String> request) throws Exception {
        return jsonPostAbsolute(AUTH + route, request, null);
    }

    private ResultActions jsonPostAbsolute(String route, Map<String, String> request, String token) throws Exception {
        var post = post(route).contentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            post.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return mvc.perform(post
                .content(json.writeValueAsString(request)).with(mockRequest -> {
                    mockRequest.setRemoteAddr(remoteAddress);
                    return mockRequest;
                }));
    }
}
