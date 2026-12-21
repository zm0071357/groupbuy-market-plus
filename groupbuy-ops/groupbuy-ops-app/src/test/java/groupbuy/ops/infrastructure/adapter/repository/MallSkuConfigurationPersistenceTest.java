package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.infrastructure.dao.MallSkuConfigurationDao;
import groupbuy.ops.types.MerchantException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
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
                    search_url VARCHAR(1024), verify_url VARCHAR(1024), credential_ciphertext VARBINARY(640))
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_sku_configuration_mapper.xml"));
        store = new MallSkuConfigurationStore(new SqlSessionTemplate(factory.getObject()).getMapper(MallSkuConfigurationDao.class),
                String.join(",", SEARCH, VERIFY, NEXT), Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Test
    void encryptsTheCredentialAndBindsItToBothDestinations() {
        store.save("mall-a", SEARCH, VERIFY, CREDENTIAL);
        assertTrue(store.findView("mall-a").orElseThrow().credentialConfigured());
        assertEquals(CREDENTIAL, store.destination("mall-a", false).credential());
        assertEquals(VERIFY, store.destination("mall-a", true).uri().toString());
        byte[] ciphertext = jdbc.queryForObject("SELECT credential_ciphertext FROM ops_mall_sku_service", byte[].class);
        assertFalse(new String(ciphertext, StandardCharsets.ISO_8859_1).contains(CREDENTIAL));
        jdbc.update("UPDATE ops_mall_sku_service SET verify_url = ? WHERE mall_id = 'mall-a'", NEXT);
        assertThrows(ShopSsoException.class, () -> store.destination("mall-a", true));
    }

    @Test
    void rejectsUnapprovedUrlWithoutCreatingConfiguration() {
        assertThrows(MerchantException.class,
                () -> store.save("mall-a", SEARCH, "https://unapproved.example/sku/verify", CREDENTIAL));
        assertTrue(store.findView("mall-a").isEmpty());
    }
}
