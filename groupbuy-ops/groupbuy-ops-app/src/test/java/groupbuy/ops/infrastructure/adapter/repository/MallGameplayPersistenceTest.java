package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.ops.adapter.repository.ISystemRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.infrastructure.dao.MallGameplayDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MallGameplayPersistenceTest {
    private static final String MALL_ID = "mall-a";
    private final ISystemRepository system = mock(ISystemRepository.class);
    private MallGameplayRepositoryAdapter repository;
    private TransactionTemplate transaction;

    @BeforeEach
    void prepare() throws Exception {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE ops_mall_gameplay_policy (
                    mall_id VARCHAR(32) PRIMARY KEY,
                    allowed_mask TINYINT NOT NULL DEFAULT 15
                )
                """);
        jdbc.execute("""
                CREATE TABLE ops_audit_log (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, actor_id BIGINT NOT NULL,
                    action VARCHAR(64), target VARCHAR(128), outcome VARCHAR(32),
                    created_at TIMESTAMP(3) DEFAULT CURRENT_TIMESTAMP(3)
                )
                """);
        doAnswer(call -> {
            jdbc.update("INSERT INTO ops_audit_log (actor_id, action, target, outcome) VALUES (?, ?, ?, ?)",
                    call.getArguments());
            return null;
        }).when(system).appendAudit(anyLong(), anyString(), anyString(), anyString());
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/mall_gameplay_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(MallGameplayDao.class);
        repository = new MallGameplayRepositoryAdapter(dao, system);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void distinguishesDefaultPermissionsFromExplicitlyDisabledPermissions() {
        assertNull(repository.view(MALL_ID).latestChange());
        assertEquals(MallGameplay.ALL, transaction.execute(status ->
                repository.withCurrent(MALL_ID, policy -> policy)));

        transaction.executeWithoutResult(status -> repository.change(MALL_ID, MallGameplay.parse(List.of()), 8));

        var view = repository.view(MALL_ID);
        assertEquals(List.of(), view.gameplay().playTypes());
        assertEquals(8, view.latestChange().actorId());
        assertNotNull(view.latestChange().changedAt());
        assertEquals("成功：普通、阶梯、老带新、免拼→全部关闭", view.latestChange().description());
        assertNull(repository.view("mall-b").latestChange());
        verify(system).appendAudit(8, "UPDATE_MALL_GAMEPLAY", MALL_ID, "成功：普通、阶梯、老带新、免拼→全部关闭");
    }

    @Test
    void auditFailureRollsBackNewPolicy() {
        doThrow(new IllegalStateException("audit unavailable")).when(system)
                .appendAudit(anyLong(), anyString(), anyString(), anyString());

        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status ->
                repository.change(MALL_ID, MallGameplay.parse(List.of("ORDINARY")), 8)));

        assertEquals(MallGameplay.ALL, repository.view(MALL_ID).gameplay());
        assertNull(repository.view(MALL_ID).latestChange());
    }
}
