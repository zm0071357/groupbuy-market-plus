package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.infrastructure.dao.MallShopDirectoryConfigurationDao;
import groupbuy.ops.types.exception.MerchantException;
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

class MallShopDirectoryConfigurationPersistenceTest {
    private static final String URL = "https://mall.example/directory";
    private static final String SECOND = "https://mall.example/directory-next";
    private static final String CREDENTIAL = "test-only-shop-directory-credential-01";
    private JdbcTemplate jdbc;
    private MallShopDirectoryConfigurationStore store;

    @BeforeEach
    void setUp() throws Exception {
        var ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("""
                CREATE TABLE ops_mall_shop_directory_configuration (
                    mall_id VARCHAR(64) PRIMARY KEY, directory_url VARCHAR(1024), bearer_enabled BOOLEAN NOT NULL DEFAULT FALSE, credential_ciphertext VARBINARY(640)
                )
                """);
        jdbc.execute("CREATE TABLE ops_mall_bearer_policy (mall_id VARCHAR(64) PRIMARY KEY, global_enabled BOOLEAN)");
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_shop_directory_configuration_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallShopDirectoryConfigurationDao.class);
        store = new MallShopDirectoryConfigurationStore(dao, URL + "," + SECOND,
                Base64.getEncoder().encodeToString(new byte[32]));
    }

    @Test
    void savesOnlyCiphertextAndReadsLatestConfiguration() {
        store.save("mall-a", URL, CREDENTIAL, true, false);
        assertEquals(URL, store.findView("mall-a").orElseThrow().directoryUrl());
        assertEquals(CREDENTIAL, store.destination("mall-a").credential());
        byte[] raw = jdbc.queryForObject("SELECT credential_ciphertext FROM ops_mall_shop_directory_configuration", byte[].class);
        assertFalse(new String(raw, StandardCharsets.ISO_8859_1).contains(CREDENTIAL));
        store.save("mall-a", SECOND, CREDENTIAL + "next", true, false);
        assertEquals(SECOND, store.destination("mall-a").uri().toString());
        assertEquals(CREDENTIAL + "next", store.destination("mall-a").credential());
    }

    @Test
    void deniesUnapprovedAddressAndInvalidatesARecordWhoseAddressWasChangedSeparately() {
        assertThrows(MerchantException.class, () -> store.save("mall-a", "https://unapproved.example/directory", CREDENTIAL, true, false));
        assertTrue(store.findView("mall-a").isEmpty());
        store.save("mall-a", URL, CREDENTIAL, true, false);
        jdbc.update("UPDATE ops_mall_shop_directory_configuration SET directory_url = ? WHERE mall_id = ?", SECOND, "mall-a");
        assertThrows(ShopSsoException.class, () -> store.destination("mall-a"));
    }
}
