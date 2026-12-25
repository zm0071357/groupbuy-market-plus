package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.infrastructure.gateway.MallSkuGateway;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository.EndpointChange;
import groupbuy.ops.infrastructure.dao.MallSkuConfigurationDao;
import groupbuy.ops.types.exception.MerchantException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MallSkuConfigurationPersistenceTest {
    private static final String SEARCH = "https://mall.example/sku/search";
    private static final String VERIFY = "https://mall.example/sku/verify";
    private static final String NEXT = "https://mall.example/sku/verify2";
    private static final String CREDENTIAL = "test-credential-for-mall-sku-only";
    private JdbcTemplate jdbc;
    private MallSkuConfigurationStore store;

    @BeforeEach
    void setup() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE ops_mall_sku_service (mall_id VARCHAR(64) PRIMARY KEY,
                    search_url VARCHAR(1024), verify_url VARCHAR(1024), credential_ciphertext VARBINARY(640),
                    search_credential_ciphertext VARBINARY(640), verify_credential_ciphertext VARBINARY(640),
                    search_bearer_enabled BOOLEAN DEFAULT FALSE, verify_bearer_enabled BOOLEAN DEFAULT FALSE,
                    search_credential_legacy BOOLEAN DEFAULT FALSE, verify_credential_legacy BOOLEAN DEFAULT FALSE,
                    legacy_search_url VARCHAR(1024), legacy_verify_url VARCHAR(1024),
                    legacy_shared_mode BOOLEAN DEFAULT FALSE)
                """);
        jdbc.execute("CREATE TABLE ops_mall_bearer_policy (mall_id VARCHAR(64) PRIMARY KEY, global_enabled BOOLEAN)");
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_sku_configuration_mapper.xml"));
        store = new MallSkuConfigurationStore(new SqlSessionTemplate(factory.getObject()).getMapper(MallSkuConfigurationDao.class),
                String.join(",", SEARCH, VERIFY, NEXT), Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Test
    void encryptsEachCredentialWithItsOwnDestinationAndEndpointIdentity() {
        store.save("mall-a", endpoint(SEARCH, CREDENTIAL), endpoint(VERIFY, CREDENTIAL + "-verify"), false);
        var view = store.findView("mall-a").orElseThrow();
        assertTrue(view.searchCredentialConfigured());
        assertTrue(view.verifyCredentialConfigured());
        assertEquals(CREDENTIAL, store.destination("mall-a", false).credential());
        assertEquals(CREDENTIAL + "-verify", store.destination("mall-a", true).credential());
        byte[] ciphertext = jdbc.queryForObject("SELECT search_credential_ciphertext FROM ops_mall_sku_service", byte[].class);
        assertFalse(new String(ciphertext, StandardCharsets.ISO_8859_1).contains(CREDENTIAL));

        jdbc.update("UPDATE ops_mall_sku_service SET verify_url = ? WHERE mall_id = 'mall-a'", NEXT);
        assertThrows(ShopSsoException.class, () -> store.destination("mall-a", true));
        assertEquals(CREDENTIAL, store.destination("mall-a", false).credential());
    }

    @Test
    void allowsOneAddressAndOnlySendsItsCredentialWhenPolicyRequiresIt() {
        store.save("mall-a", new EndpointChange(SEARCH, false, CREDENTIAL, false),
                null, false);
        assertNull(store.destination("mall-a", false).credential());
        assertThrows(ShopSsoException.class, () -> store.destination("mall-a", true));
        jdbc.update("INSERT INTO ops_mall_bearer_policy (mall_id, global_enabled) VALUES ('mall-a', TRUE)");
        assertEquals(CREDENTIAL, store.destination("mall-a", false).credential());
        store.save("mall-a", new EndpointChange(SEARCH, false, null, false), endpoint(VERIFY, CREDENTIAL), false);
        assertThrows(ShopSsoException.class, () -> store.destination("mall-a", false));
    }

    @Test
    void treatsVerifyAsUnconfiguredWhenOnlySearchIsSet() {
        store.save("mall-a", endpoint(SEARCH, CREDENTIAL), null, false);
        var gateway = new MallSkuGateway(store, new ObjectMapper());
        assertTrue(gateway.verifyIfConfigured("mall-a", "shop-a", List.of("sku-a")).isEmpty());
    }

    @Test
    void preservesMigratedSearchCredentialAfterVerifyAddressAndCredentialChange() throws Exception {
        byte[] nonce = new byte[12];
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(new byte[32], "AES"), new GCMParameterSpec(128, nonce));
        cipher.updateAAD(("mall-sku-service\nmall-a\n" + SEARCH + "\n" + VERIFY).getBytes(StandardCharsets.UTF_8));
        byte[] payload = cipher.doFinal(CREDENTIAL.getBytes(StandardCharsets.UTF_8));
        byte[] legacy = ByteBuffer.allocate(nonce.length + payload.length).put(nonce).put(payload).array();
        jdbc.update("""
                INSERT INTO ops_mall_sku_service (mall_id, search_url, verify_url, credential_ciphertext)
                VALUES ('mall-a', ?, ?, ?)
                """, SEARCH, VERIFY, legacy);
        var otherServiceTables = List.of("ops_shop_authorization_configuration",
                "ops_mall_shop_directory_configuration", "ops_mall_customer_profile_configuration");
        for (String table : otherServiceTables) {
            jdbc.execute("CREATE TABLE " + table + " (mall_id VARCHAR(32) PRIMARY KEY, "
                    + "credential_ciphertext VARBINARY(1024), bearer_enabled BOOLEAN DEFAULT FALSE)");
            jdbc.update("INSERT INTO " + table + " (mall_id, credential_ciphertext) VALUES (?, ?)", "mall-a", legacy);
        }
        // H2 使用已布置的迁移后结构，执行发布脚本中实际的回填语句。
        var migration = new ClassPathResource("db/migration/2026-12-23-4-mall-bearer-policy.sql");
        String sql = migration.getContentAsString(StandardCharsets.UTF_8);
        String backfill = sql.substring(sql.indexOf("START TRANSACTION;") + "START TRANSACTION;".length(),
                sql.indexOf("COMMIT;"));
        for (String statement : backfill.split(";")) {
            if (!statement.isBlank()) {
                jdbc.execute(statement);
            }
        }
        for (String table : otherServiceTables) {
            assertEquals(Boolean.TRUE, jdbc.queryForObject("SELECT bearer_enabled FROM " + table, Boolean.class));
        }
        assertTrue(store.findView("mall-a").orElseThrow().legacySharedCredential());
        assertEquals(CREDENTIAL, store.destination("mall-a", false).credential());
        assertEquals(CREDENTIAL, store.destination("mall-a", true).credential());
        store.save("mall-a", new EndpointChange(SEARCH, true, null, true), endpoint(NEXT, CREDENTIAL + "-next"), false);
        assertEquals(CREDENTIAL + "-next", store.destination("mall-a", true).credential());
        assertEquals(CREDENTIAL, store.destination("mall-a", false).credential());
        assertFalse(store.findView("mall-a").orElseThrow().legacySharedCredential());
        assertNull(jdbc.queryForObject("SELECT credential_ciphertext FROM ops_mall_sku_service", byte[].class));
        store.save("mall-a", endpoint(SEARCH, CREDENTIAL + "-search"), null, false);
        assertNull(jdbc.queryForObject("SELECT legacy_search_url FROM ops_mall_sku_service", String.class));
        assertNull(jdbc.queryForObject("SELECT legacy_verify_url FROM ops_mall_sku_service", String.class));
    }

    @Test
    void leavesUnsubmittedVerifyEndpointAloneEvenIfItsAllowlistEntryWasRemoved() {
        store.save("mall-a", endpoint(SEARCH, CREDENTIAL), endpoint(VERIFY, CREDENTIAL), false);
        jdbc.update("UPDATE ops_mall_sku_service SET verify_url = 'https://unapproved.example/verify'");
        store.save("mall-a", endpoint(SEARCH, CREDENTIAL + "-search"), null, false);
        assertEquals("https://unapproved.example/verify", store.findView("mall-a").orElseThrow().verifyUrl());
        assertEquals(CREDENTIAL + "-search", store.destination("mall-a", false).credential());
    }

    @Test
    void rejectsUnapprovedUrlWithoutCreatingConfiguration() {
        assertThrows(MerchantException.class,
                () -> store.save("mall-a", endpoint(SEARCH, CREDENTIAL),
                        endpoint("https://unapproved.example/sku/verify", CREDENTIAL), false));
        assertTrue(store.findView("mall-a").isEmpty());
    }

    private static EndpointChange endpoint(String url, String credential) {
        return new EndpointChange(url, true, credential, false);
    }
}
