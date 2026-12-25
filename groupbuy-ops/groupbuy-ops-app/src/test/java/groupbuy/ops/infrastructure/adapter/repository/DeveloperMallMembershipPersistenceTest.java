package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.cases.mall.developer.IDeveloperMallCollaborationCaseService;
import groupbuy.ops.cases.mall.developer.IOpsDeveloperMallRecoveryCaseService;
import groupbuy.ops.cases.mall.developer.impl.DeveloperMallCollaborationCaseService;
import groupbuy.ops.cases.mall.developer.impl.OpsDeveloperMallRecoveryCaseService;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallCredentialIssuanceRepository;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum;
import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity.TransferStatus;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.account.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionGrantVO;
import groupbuy.ops.domain.account.ops.model.valobj.PermissionKindEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.infrastructure.dao.IDeveloperMallDao;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.exception.OpsException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum.MERCHANT;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeveloperMallMembershipPersistenceTest {
    private DeveloperMallService developer;
    private IDeveloperMallCollaborationCaseService collaboration;
    private IOpsDeveloperMallRecoveryCaseService recoveryCase;
    private JdbcTemplate jdbc;
    private IPlatformLoginRepository identities;

    @BeforeEach
    void setUp() throws Exception {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(dataSource);
        // 只准备迁移所依赖的历史表，成员表与回填由发布使用的版本化 SQL 创建。
        jdbc.execute("CREATE TABLE merchant_account (id BIGINT UNSIGNED PRIMARY KEY, role VARCHAR(32))");
        jdbc.execute("CREATE TABLE merchant_onboarding_submission (applicant_id BIGINT, idempotency_key VARCHAR(64))");
        jdbc.execute("CREATE TABLE ops_mall_application (applicant_id VARCHAR(128), mall_id VARCHAR(32), name VARCHAR(100), "
                + "submission_key VARCHAR(64), status VARCHAR(20), applicant_source VARCHAR(16))");
        jdbc.execute("CREATE TABLE platform_login_identity (account_type VARCHAR(16), account_id BIGINT, "
                + "username VARCHAR(64), verified_email VARCHAR(254))");
        for (long id : List.of(1L, 2L, 3L, 4L)) {
            jdbc.update("INSERT INTO merchant_account VALUES (?, 'MALL_DEVELOPER')", id);
            jdbc.update("INSERT INTO platform_login_identity VALUES ('MERCHANT', ?, ?, ?)", id, "developer-" + id, email(id));
        }
        jdbc.update("INSERT INTO ops_mall_application VALUES ('1', 'legacy-mall', '存量商城', 'old-key', 'OPENED', 'MERCHANT')");
        jdbc.update("INSERT INTO merchant_onboarding_submission VALUES (1, 'old-key')");
        jdbc.update("INSERT INTO ops_mall_application VALUES ('4', 'unverified', '来源不明', 'other-key', 'OPENED', 'MERCHANT')");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/2026-12-19-2-developer-mall-membership.sql"))
                .execute(dataSource);

        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/developer_mall_mapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        var adapter = new DeveloperMallRepository();
        ReflectionTestUtils.setField(adapter, "dao", session.getMapper(IDeveloperMallDao.class));
        ReflectionTestUtils.setField(adapter, "credentialIssuance", mock(IDeveloperMallCredentialIssuanceRepository.class));
        var proxy = new ProxyFactory(adapter);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(dataSource),
                new AnnotationTransactionAttributeSource()));
        developer = new DeveloperMallService();
        identities = mock(IPlatformLoginRepository.class);
        for (long id : List.of(1L, 2L, 3L, 4L)) {
            var identity = new PlatformLoginIdentityVO(MERCHANT, id, "developer-" + id, email(id));
            when(identities.findByAccount(MERCHANT, id)).thenReturn(Optional.of(identity));
        }
        var repository = (IDeveloperMallRepository) proxy.getProxy();
        ReflectionTestUtils.setField(developer, "malls", repository);
        collaboration = new DeveloperMallCollaborationCaseService(repository, developer);
        recoveryCase = new OpsDeveloperMallRecoveryCaseService(developer);
        ReflectionTestUtils.setField(developer, "identities", identities);
    }

    @Test
    void joinsMultipleMallsWithIndependentGrantsAndTransfersOwnership() {
        developer.establishInitialOwner("mall-one", "一号商城", 1);
        developer.establishInitialOwner("mall-two", "二号商城", 1);
        var page = developer.listAccess(1, 0, 1);
        assertNotNull(page.nextAfter());
        assertEquals("legacy-mall", page.items().get(0).mallId());
        assertEquals(2, developer.listAccess(1, page.nextAfter(), 100).items().size());
        assertTrue(developer.listAccess(4, 0, 100).items().isEmpty());

        var invitation = developer.invite(1, "mall-one", " DEV2@example.com ", List.of("CREDENTIAL"));
        assertEquals(email(2), invitation.email());
        assertEquals(invitation.id(), developer.invite(1, "mall-one", email(2), List.of("CREDENTIAL")).id());
        assertEquals(invitation.id(), developer.receivedInvitations(2, 0, 10).items().get(0).id());
        assertThrows(MerchantException.class, () -> collaboration.acceptInvitation(3, invitation.id()));
        collaboration.acceptInvitation(2, invitation.id());
        collaboration.acceptInvitation(2, invitation.id());

        var second = developer.invite(1, "mall-two", email(2), List.of("LOGS"));
        collaboration.acceptInvitation(2, second.id());
        assertEquals(2, developer.listAccess(2, 0, 10).items().size());
        developer.requirePermission("mall-one", 2, DeveloperMallPermissionEnum.CREDENTIAL);
        assertEquals(MerchantErrorCodeEnum.FORBIDDEN, assertThrows(MerchantException.class,
                () -> developer.requirePermission("mall-two", 2, DeveloperMallPermissionEnum.CREDENTIAL)).getError());

        var transfer = developer.startTransfer(1, "mall-one", 2);
        assertThrows(MerchantException.class, () -> collaboration.acceptTransfer(3, transfer.id()));
        assertEquals(transfer.id(), developer.receivedTransfers(2, 0, 10).items().get(0).id());
        collaboration.acceptTransfer(2, transfer.id());
        developer.establishInitialOwner("mall-one", "一号商城", 1);
        assertTrue(developer.detail(2, "mall-one").owner());
        assertFalse(developer.detail(1, "mall-one").owner());
        assertTrue(developer.detail(1, "mall-one").permissions().isEmpty());
        assertTrue(developer.detail(1, "mall-two").owner());
    }

    @Test
    void recoveryRequiresPlatformReviewAndRemovesPriorMallMembershipOnly() {
        developer.establishInitialOwner("one", "一号商城", 1);
        developer.establishInitialOwner("two", "二号商城", 1);
        var recovery = developer.applyForRecovery(3, "one", "商城主体证明文件编号 1234");
        assertThrows(MerchantException.class, () -> collaboration.acceptTransfer(3, recovery.id()));
        var denied = new SessionIdentityVO(42, "operator", "运营", 0, Set.of(RoleCodeEnum.OPERATOR), List.of());
        assertThrows(OpsException.class, () -> recoveryCase.reviewRecovery(denied, recovery.id(), true, "已核验"));
        var reviewer = new SessionIdentityVO(42, "operator", "运营", 0, Set.of(RoleCodeEnum.OPERATOR),
                List.of(new PermissionGrantVO("onboarding:application:review", null, "审核入驻",
                        PermissionKindEnum.ACTION, 1)));
        assertEquals(recovery.id(), recoveryCase.recoveryRequests(reviewer, "PENDING_REVIEW", 0, 10).items().get(0).id());
        recoveryCase.reviewRecovery(reviewer, recovery.id(), true, "已核验");
        collaboration.acceptTransfer(3, recovery.id());

        assertTrue(developer.detail(3, "one").owner());
        assertThrows(MerchantException.class, () -> developer.detail(1, "one"));
        assertTrue(developer.detail(1, "two").owner());
        var completed = developer.ownRecoveryRequests(3, 0, 10).items().get(0);
        assertEquals(TransferStatus.ACCEPTED, completed.status());
        assertEquals("已核验", completed.reviewNote());
        assertEquals(42L, jdbc.queryForObject("SELECT reviewer_id FROM ops_developer_mall_transfer WHERE id = ?",
                Long.class, recovery.id()));
    }

    @Test
    void failedInvitationStatusWriteRollsBackTheNewMembership() {
        developer.establishInitialOwner("rollback", "回滚商城", 1);
        var invitation = developer.invite(1, "rollback", email(2), List.of("CREDENTIAL"));
        jdbc.execute("ALTER TABLE ops_developer_mall_invitation ADD CHECK (accepted_by IS NULL)");

        assertThrows(DataIntegrityViolationException.class, () -> collaboration.acceptInvitation(2, invitation.id()));

        assertTrue(developer.listAccess(2, 0, 10).items().isEmpty());
        assertEquals(invitation.id(), developer.receivedInvitations(2, 0, 10).items().get(0).id());
    }

    @Test
    void removingAMemberCancelsTheirPendingTransfer() {
        developer.establishInitialOwner("one", "一号商城", 1);
        var invitation = developer.invite(1, "one", email(2), List.of());
        collaboration.acceptInvitation(2, invitation.id());
        var transfer = developer.startTransfer(1, "one", 2);

        developer.removeMember(1, "one", 2);

        assertEquals(TransferStatus.CANCELED, developer.issuedTransfers(1, "one", 0, 10).items().get(0).status());
        assertThrows(MerchantException.class, () -> collaboration.acceptTransfer(2, transfer.id()));
        assertTrue(developer.detail(1, "one").owner());
    }

    private static String email(long id) {
        return "dev" + id + "@example.com";
    }
}
