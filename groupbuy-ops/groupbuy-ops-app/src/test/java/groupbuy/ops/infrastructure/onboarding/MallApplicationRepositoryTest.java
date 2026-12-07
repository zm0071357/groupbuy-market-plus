package groupbuy.ops.infrastructure.onboarding;

import groupbuy.ops.domain.onboarding.MallApplication;
import groupbuy.ops.domain.onboarding.MallApplication.Status;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MallApplicationRepositoryTest {

    @Test
    void applicationMigrationAndMapperKeepApplicantIsolationAndPreserveReviewedState() throws Exception {
        String path = "/db/migration/2026-12-07-1-mall-onboarding.sql";
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL");
        try (var initialization = source.getConnection();
             var resource = new InputStreamReader(getClass().getResourceAsStream(path), StandardCharsets.UTF_8)) {
            RunScript.execute(initialization, resource);
            var config = new Configuration(new Environment("onboarding", new JdbcTransactionFactory(), source));
            config.addMapper(MallApplicationDao.class);
            try (var session = new SqlSessionFactoryBuilder().build(config).openSession(true)) {
                var repository = new MyBatisMallApplicationRepository(session.getMapper(MallApplicationDao.class));
                assertTrue(repository.insert(application("applicant-a")));
                var duplicate = assertThrows(PersistenceException.class,
                        () -> repository.insert(application("applicant-a")));
                assertInstanceOf(SQLIntegrityConstraintViolationException.class, duplicate.getCause());
                assertTrue(repository.insert(application("applicant-b")));
                assertEquals(2, repository.count(Status.PENDING_REVIEW));

                MallApplication first = repository.find("mall-a", "applicant-a").orElseThrow();
                MallApplication second = repository.find("mall-a", "applicant-b").orElseThrow();
                assertEquals("applicant-a", first.applicantId());
                assertNotEquals(first.id(), second.id());

                var reviewed = first.transition(Status.PENDING_OPEN, null, false, null, Instant.now());
                assertTrue(repository.update(reviewed, Status.PENDING_REVIEW));
                assertFalse(repository.update(first, Status.PENDING_REVIEW));
                assertEquals(Status.PENDING_OPEN, repository.find(first.id(), true).orElseThrow().status());
                assertEquals(second.id(), repository.list(Status.PENDING_REVIEW, first.id(), 10).get(0).id());
            }
        }
    }

    private static MallApplication application(String applicant) {
        return new MallApplication(0, UUID.randomUUID().toString(), applicant, "mall-a", "测试商城",
                "https://mall.example.com/group-buy", "测试联系人", "contact@example.com",
                Status.PENDING_REVIEW, null, false, null, Instant.EPOCH, Instant.EPOCH);
    }
}
