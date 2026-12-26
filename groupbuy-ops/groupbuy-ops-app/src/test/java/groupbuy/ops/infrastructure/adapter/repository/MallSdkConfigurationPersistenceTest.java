package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.cases.mall.integration.*;
import groupbuy.ops.domain.mall.developer.adapter.repository.*;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.model.valobj.StandardEndpointPlan.*;
import groupbuy.ops.infrastructure.dao.*;
import groupbuy.ops.types.exception.MerchantException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** 真实 Mapper 与商城行锁事务。最后一项故障时，前四项、开关和版本必须全部回滚。 */
class MallSdkConfigurationPersistenceTest {
    @Test void allOrNothingEvenWhenLastWriteFails() throws Exception {
        String base = "https://mall.example.com/partner/v1.0";
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(db);
        jdbc.execute("CREATE TABLE ops_developer_mall (mall_id VARCHAR(32) PRIMARY KEY, mall_name VARCHAR(100), owner_account_id BIGINT, service_config_revision BIGINT DEFAULT 0)");
        jdbc.update("INSERT INTO ops_developer_mall VALUES ('a','商城',1,0)");
        jdbc.execute("CREATE TABLE ops_mall_bearer_policy (mall_id VARCHAR(64) PRIMARY KEY, global_enabled BOOLEAN)");
        for (var endpoint : Map.of("shop_authorization","verification","mall_shop_directory","directory",
                "mall_customer_profile","profile").entrySet()) {
            jdbc.execute("CREATE TABLE ops_" + endpoint.getKey() + "_configuration (mall_id VARCHAR(32) PRIMARY KEY, "
                    + endpoint.getValue() + "_url VARCHAR(1024), credential_ciphertext VARBINARY(1024), bearer_enabled BOOLEAN DEFAULT FALSE)");
        }
        jdbc.execute("""
                CREATE TABLE ops_mall_sku_service (mall_id VARCHAR(64) PRIMARY KEY,
                    search_url VARCHAR(1024), verify_url VARCHAR(1024), credential_ciphertext VARBINARY(640),
                    search_credential_ciphertext VARBINARY(640), verify_credential_ciphertext VARBINARY(640),
                    search_bearer_enabled BOOLEAN DEFAULT FALSE, verify_bearer_enabled BOOLEAN DEFAULT FALSE,
                    search_credential_legacy BOOLEAN DEFAULT FALSE, verify_credential_legacy BOOLEAN DEFAULT FALSE,
                    legacy_search_url VARCHAR(1024), legacy_verify_url VARCHAR(1024), legacy_shared_mode BOOLEAN DEFAULT FALSE)
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(db);
        factory.setMapperLocations(Arrays.stream(new String[]{"developer_mall","shop_authorization_configuration",
                        "mall_shop_directory_configuration","mall_customer_profile_configuration","mall_bearer_policy","mall_sku_configuration"})
                .map(name -> new ClassPathResource("mybatis/mapper/" + name + "_mapper.xml")).toArray(ClassPathResource[]::new));
        var session = new SqlSessionTemplate(factory.getObject());
        var repo = new DeveloperMallRepository();
        ReflectionTestUtils.setField(repo,"dao",session.getMapper(IDeveloperMallDao.class));
        ReflectionTestUtils.setField(repo,"credentialIssuance",mock(IDeveloperMallCredentialIssuanceRepository.class));
        var proxy = new ProxyFactory(repo);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(db),new AnnotationTransactionAttributeSource()));
        var malls = (IDeveloperMallRepository) proxy.getProxy();
        var permissions = mock(DeveloperMallService.class);
        var policy = new MallBearerPolicyCase(permissions,malls,new MallBearerPolicyStore(session.getMapper(MallBearerPolicyDao.class)));
        String encryption = Base64.getEncoder().encodeToString(new byte[32]);
        var auth = new ShopAuthorizationConfigurationCase(permissions,malls,new ShopAuthorizationConfigurationStore(
                session.getMapper(ShopAuthorizationConfigurationDao.class),base+"/shop/authorize",encryption),policy);
        var shops = new MallShopDirectoryConfigurationCase(permissions,malls,new MallShopDirectoryConfigurationStore(
                session.getMapper(MallShopDirectoryConfigurationDao.class),base+"/shop/profile",encryption),policy);
        var sku = new MallSkuConfigurationCase(permissions,malls,new MallSkuConfigurationStore(
                session.getMapper(MallSkuConfigurationDao.class),base+"/sku/search,"+base+"/sku/verify",encryption),policy);
        var customer = new MallCustomerProfileConfigurationCase(permissions,malls,new MallCustomerProfileConfigurationStore(
                session.getMapper(MallCustomerProfileConfigurationDao.class),"a="+base+"/customer/eligibility",encryption),policy);
        var wizard = new MallSdkConfigurationCase(permissions,malls,policy,auth,shops,sku,customer);
        Map<String,Change> settings = new LinkedHashMap<>();
        Map<String,String> tokens = new LinkedHashMap<>();
        for (Endpoint e : Endpoint.values()) {
            settings.put(e.key,new Change(false,"REPLACE"));
            tokens.put(e.key,"t".repeat(32));
        }
        var draft = new Draft("v1","0",base,true,true,settings);
        assertTrue(wizard.preview(1,"a",draft).canApply());
        jdbc.execute("ALTER TABLE ops_mall_customer_profile_configuration ADD CONSTRAINT simulate_failure CHECK (mall_id <> 'a')");
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> wizard.apply(1,"a",draft,tokens));
        assertEquals("0",wizard.snapshot(1,"a").revision());
        assertTrue(wizard.snapshot(1,"a").items().stream().allMatch(i -> i.currentUrl() == null));
        jdbc.execute("ALTER TABLE ops_mall_customer_profile_configuration DROP CONSTRAINT simulate_failure");
        var saved = wizard.apply(1,"a",draft,tokens);
        assertEquals("1",saved.revision());
        assertTrue(saved.template().contains("path-prefix: \"/partner/v1.0\""));
        assertTrue(saved.globalEnabled());
        assertTrue(saved.items().stream().allMatch(i -> i.credentialConfigured() && i.effectiveBearer()));
        assertFalse(saved.template().contains("t".repeat(32)));
        auth.save(1,"a",base+"/shop/authorize","y".repeat(32),false);
        assertEquals("2",wizard.snapshot(1,"a").revision());
        assertThrows(MerchantException.class, () -> wizard.apply(1,"a",draft,tokens));
    }
}
