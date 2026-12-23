package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.infrastructure.dao.MallBearerPolicyDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MallBearerPolicyPersistenceTest {
    @Test
    void validatesOnlyConfiguredEndpointsInTheTargetMall() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE ops_mall_bearer_policy (mall_id VARCHAR(32) PRIMARY KEY, global_enabled BOOLEAN NOT NULL)");
        jdbc.execute("CREATE TABLE ops_shop_authorization_configuration (mall_id VARCHAR(32) PRIMARY KEY, credential_ciphertext VARBINARY(640))");
        jdbc.execute("CREATE TABLE ops_mall_shop_directory_configuration (mall_id VARCHAR(32) PRIMARY KEY, credential_ciphertext VARBINARY(640))");
        jdbc.execute("CREATE TABLE ops_mall_customer_profile_configuration (mall_id VARCHAR(32) PRIMARY KEY, credential_ciphertext VARBINARY(1024))");
        jdbc.execute("""
                CREATE TABLE ops_mall_sku_service (
                    mall_id VARCHAR(32) PRIMARY KEY, search_url VARCHAR(1024), verify_url VARCHAR(1024),
                    search_credential_ciphertext VARBINARY(640), verify_credential_ciphertext VARBINARY(640)
                )
                """);
        jdbc.update("INSERT INTO ops_shop_authorization_configuration VALUES (?, ?)", "mall-a", new byte[] {1});
        jdbc.update("INSERT INTO ops_mall_shop_directory_configuration VALUES (?, NULL)", "mall-b");
        jdbc.update("INSERT INTO ops_mall_customer_profile_configuration VALUES (?, NULL)", "mall-a");
        jdbc.update("INSERT INTO ops_mall_sku_service VALUES (?, ?, NULL, NULL, NULL)", "mall-a", "https://example.test/search");

        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(source);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_bearer_policy_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallBearerPolicyDao.class);
        var store = new MallBearerPolicyStore(dao);

        assertFalse(store.isGlobalEnabled("mall-a"));
        assertEquals(List.of("SKU 搜索", "用户资格查询"), store.findConfiguredEndpointsWithoutCredential("mall-a"));
        assertEquals(List.of("店铺资料服务"), store.findConfiguredEndpointsWithoutCredential("mall-b"));
        store.saveGlobalEnabled("mall-b", true);
        assertTrue(store.isGlobalEnabled("mall-b"));
        assertFalse(store.isGlobalEnabled("mall-a"));
        store.saveGlobalEnabled("mall-b", false);
        assertFalse(store.isGlobalEnabled("mall-b"));
    }
}
