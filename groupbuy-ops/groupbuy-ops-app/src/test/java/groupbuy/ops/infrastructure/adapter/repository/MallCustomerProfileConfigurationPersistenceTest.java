package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.infrastructure.dao.MallCustomerProfileConfigurationDao;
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
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MallCustomerProfileConfigurationPersistenceTest {
    private static final String URL_A = "https://mall-a.example.test/customer-profile";
    private static final String URL_A_NEXT = "https://mall-a.example.test/customer-profile/v=2";
    private static final String URL_B = "https://mall-b.example.test/customer-profile";
    private static final String TOKEN_A = "test-only-customer-profile-token-mall-a";
    private static final String TOKEN_B = "test-only-customer-profile-token-mall-b";
    private static final byte[] TEST_KEY = new byte[32];

    private JdbcTemplate jdbc;
    private MallCustomerProfileConfigurationStore store;

    @BeforeEach
    void setUp() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE ops_mall_customer_profile_configuration (
                    mall_id VARCHAR(32) PRIMARY KEY,
                    profile_url VARCHAR(1024) NOT NULL,
                    bearer_enabled BOOLEAN NOT NULL DEFAULT FALSE, credential_ciphertext VARBINARY(1024)
                )
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_customer_profile_configuration_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallCustomerProfileConfigurationDao.class);
        store = new MallCustomerProfileConfigurationStore(dao,
                "mall-a=" + URL_A + ",mall-a=" + URL_A_NEXT + ",mall-b=" + URL_B
                        + ",mall-a=http://mall-a.example.test/customer-profile",
                Base64.getEncoder().encodeToString(TEST_KEY));
    }

    @Test
    void storesIndependentMallDestinationsAndCredentialsUsingSharedFormat() throws Exception {
        store.save("mall-a", URL_A, TOKEN_A, true, false);
        store.save("mall-b", URL_B, TOKEN_B, true, false);
        assertEquals(URL_A, store.findView("mall-a").orElseThrow().profileUrl());
        assertEquals(URL_B, store.findView("mall-b").orElseThrow().profileUrl());
        assertTrue(store.findView("mall-b").orElseThrow().credentialConfigured());
        assertEquals(TOKEN_A, readUsingCoreFormat("mall-a", URL_A));
        assertEquals(TOKEN_B, readUsingCoreFormat("mall-b", URL_B));

        store.save("mall-a", URL_A_NEXT, TOKEN_A + "-next", true, false);
        assertEquals(URL_A_NEXT, store.findView("mall-a").orElseThrow().profileUrl());
        assertEquals(TOKEN_A + "-next", readUsingCoreFormat("mall-a", URL_A_NEXT));
        assertEquals(TOKEN_B, readUsingCoreFormat("mall-b", URL_B));
    }

    @Test
    void rejectsUnapprovedOrNonHttpsDestinationAndInvalidBearerValue() {
        assertThrows(MerchantException.class, () -> store.save("mall-a", URL_A + "?other=1", TOKEN_A, true, false));
        assertThrows(MerchantException.class, () -> store.save("mall-a", "http://mall-a.example.test/customer-profile", TOKEN_A, true, false));
        assertThrows(MerchantException.class, () -> store.save("mall-a", URL_A, TOKEN_A + "\n", true, false));
        assertTrue(store.findView("mall-a").isEmpty());
    }

    @Test
    void cannotUseDestinationApprovedForAnotherMall() {
        assertThrows(MerchantException.class, () -> store.save("mall-a", URL_B, TOKEN_A, true, false));
        assertThrows(MerchantException.class, () -> store.save("mall-b", URL_A, TOKEN_B, true, false));
        assertTrue(store.findView("mall-a").isEmpty());
        assertTrue(store.findView("mall-b").isEmpty());
    }

    private String readUsingCoreFormat(String mallId, String url) throws Exception {
        byte[] stored = jdbc.queryForObject(
                "SELECT credential_ciphertext FROM ops_mall_customer_profile_configuration WHERE mall_id = ?",
                byte[].class, mallId);
        assertTrue(stored.length > 28);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(TEST_KEY, "AES"),
                new GCMParameterSpec(128, Arrays.copyOfRange(stored, 0, 12)));
        cipher.updateAAD(("mall-customer-profile\n" + mallId + "\n" + url).getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(stored, 12, stored.length - 12), StandardCharsets.UTF_8);
    }
}
