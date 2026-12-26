package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.cases.mall.developer.DeveloperMallCredentialCaseService;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallCredentialIssuanceRepository;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.infrastructure.dao.IDeveloperMallCredentialIssuanceDao;
import groupbuy.ops.infrastructure.dao.IDeveloperMallDao;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CREDENTIAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DeveloperMallCredentialIssuancePersistenceTest {

    private JdbcTemplate jdbc;
    private DeveloperMallService developer;
    private IDeveloperMallCredentialIssuanceRepository issuance;
    private IDeveloperMallRepository malls;
    private DataSourceTransactionManager transactionManager;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE ops_developer_mall (mall_id VARCHAR(32) PRIMARY KEY, mall_name VARCHAR(100),
                    owner_account_id BIGINT)
                """);
        jdbc.execute("""
                CREATE TABLE ops_developer_mall_member (id BIGINT AUTO_INCREMENT PRIMARY KEY, mall_id VARCHAR(32),
                    account_id BIGINT, permissions VARCHAR(100))
                """);
        jdbc.execute("CREATE TABLE platform_login_identity (account_type VARCHAR(16), account_id BIGINT, username VARCHAR(64))");
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/2026-12-19-3-developer-mall-credential-issuance.sql")).execute(dataSource);

        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/developer_mall_mapper.xml"),
                new ClassPathResource("mybatis/mapper/developer_mall_credential_issuance_mapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        transactionManager = new DataSourceTransactionManager(dataSource);
        issuance = transactionalProxy(IDeveloperMallCredentialIssuanceRepository.class,
                new DeveloperMallCredentialIssuanceRepository(
                        session.getMapper(IDeveloperMallCredentialIssuanceDao.class)));
        var adapter = new DeveloperMallRepository();
        ReflectionTestUtils.setField(adapter, "dao", session.getMapper(IDeveloperMallDao.class));
        ReflectionTestUtils.setField(adapter, "credentialIssuance", issuance);
        malls = transactionalProxy(IDeveloperMallRepository.class, adapter);
        developer = new DeveloperMallService();
        ReflectionTestUtils.setField(developer, "malls", malls);
        developer.establishInitialOwner("mall-one", "一号商城", 1);
        jdbc.update("INSERT INTO ops_developer_mall_member (mall_id, account_id, permissions) VALUES (?, ?, ?)",
                "mall-one", 2, "CREDENTIAL");
    }

    @Test
    void remoteSigningHoldsNoTransactionAndRejectsConcurrentRevocationUntilConfirmed() {
        var executor = Executors.newSingleThreadExecutor();
        try {
            var core = mock(ICoreMallManagementPort.class);
            when(core.rotateMallCredential("mall-one")).thenAnswer(call -> {
                assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
                var revocation = executor.submit(() -> assertThrows(MerchantException.class,
                        () -> developer.updateMember(1, "mall-one", 2, List.of())));
                assertEquals(MerchantErrorCodeEnum.CONFLICT, revocation.get(2, TimeUnit.SECONDS).getError());
                return new CredentialVO("mall-one", "test-credential");
            });
            var signing = transactionalProxy(DeveloperMallCredentialCaseService.class,
                    new DeveloperMallCredentialCaseService(developer, malls, issuance, core));

            assertEquals("test-credential", signing.issue(2, "mall-one").token());

            developer.updateMember(1, "mall-one", 2, List.of());
            assertThrows(MerchantException.class,
                    () -> developer.requirePermission("mall-one", 2, CREDENTIAL));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void lateCompletionCannotClearAnotherAttempt() {
        String expired = UUID.randomUUID().toString();
        String current = UUID.randomUUID().toString();
        reserve(expired);
        jdbc.update("UPDATE ops_developer_mall SET credential_issuance_expires_at = "
                + "TIMESTAMPADD(SECOND, -1, CURRENT_TIMESTAMP(3)) WHERE mall_id = 'mall-one'");
        reserve(current);

        assertFalse(issuance.finish("mall-one", expired));
        assertThrows(MerchantException.class, () -> developer.updateMember(1, "mall-one", 2, List.of()));
        assertTrue(issuance.finish("mall-one", current));
        developer.updateMember(1, "mall-one", 2, List.of());
    }

    @Test
    void interfaceCredentialDoesNotGrantWebhookAccessAndRevocationIsImmediate() {
        var core = mock(ICoreMallManagementPort.class);
        var signing = transactionalProxy(DeveloperMallCredentialCaseService.class,
                new DeveloperMallCredentialCaseService(developer, malls, issuance, core));
        assertThrows(MerchantException.class, () -> signing.webhookStatus(2, "mall-one"));
        assertThrows(MerchantException.class, () -> signing.generateWebhook(2, "mall-one", 0));
        var pending = new ICoreMallManagementPort.WebhookSecretVO(1, "test-only");
        when(core.generateWebhook("mall-one", 2, 0)).thenReturn(pending);
        developer.updateMember(1, "mall-one", 2, List.of("WEBHOOK_KEY"));
        assertEquals(pending, signing.generateWebhook(2, "mall-one", 0));
        assertThrows(MerchantException.class, () -> signing.issue(2, "mall-one"));
        developer.updateMember(1, "mall-one", 2, List.of());
        assertThrows(MerchantException.class, () -> signing.activateWebhook(2, "mall-one", 1));
        signing.activateWebhook(1, "mall-one", 1);
        org.mockito.Mockito.verify(core).activateWebhook("mall-one", 1, 1);
    }

    private void reserve(String attemptId) {
        malls.withLockedMall("mall-one", mall -> {
            issuance.reserve("mall-one", attemptId);
            return null;
        });
    }

    private <T> T transactionalProxy(Class<T> type, T target) {
        var proxy = new ProxyFactory(target);
        proxy.addAdvice(new TransactionInterceptor(transactionManager, new AnnotationTransactionAttributeSource()));
        return type.cast(proxy.getProxy());
    }
}
