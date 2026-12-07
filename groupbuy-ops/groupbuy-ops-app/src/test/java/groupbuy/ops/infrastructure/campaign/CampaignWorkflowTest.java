package groupbuy.ops.infrastructure.campaign;

import groupbuy.ops.domain.campaign.Campaign;
import groupbuy.ops.domain.campaign.CampaignProductPort;
import groupbuy.ops.domain.campaign.CampaignService;
import groupbuy.ops.domain.campaign.CampaignSubmission;
import groupbuy.ops.domain.campaign.CampaignSubmissionService;
import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CampaignWorkflowTest {
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private CampaignService campaigns;
    private CampaignSubmissionService submissions;
    private CampaignProductPort product;
    private Instant now;

    @BeforeEach
    void setup() {
        JdbcDataSource db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/2026-12-07-2-platform-campaign.sql")).execute(db);
        jdbc = new JdbcTemplate(db);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(db));
        transaction.setIsolationLevelName("ISOLATION_READ_COMMITTED");
        var repository = new JdbcCampaignRepository(new NamedParameterJdbcTemplate(db));
        var core = mock(CoreConfigurationPort.class);
        when(core.listMalls("", 100)).thenReturn(List.of(
                new CoreConfigurationPort.Mall("mall-a", "商城 A", true, "https://a.example/cb"),
                new CoreConfigurationPort.Mall("mall-b", "商城 B", true, "https://b.example/cb")));
        var audit = mock(SystemRepository.class);
        product = mock(CampaignProductPort.class);
        campaigns = new CampaignService(repository, core, audit);
        submissions = new CampaignSubmissionService(repository, campaigns, product, audit);
        now = Instant.now();
    }

    @Test
    void repeatedSubmissionReplaysAndAnotherMallCannotReadIt() {
        long campaignId = publish();
        var submitted = write(() -> submissions.submit(campaignId, "mall-a", "same", "actor-a", "sku", new BigDecimal("9.90")));
        var replay = write(() -> submissions.submit(campaignId, "mall-a", "same", "actor-a", "sku", new BigDecimal("9.9")));
        assertEquals(submitted.id(), replay.id());
        assertEquals(1, submissions.pendingCount());
        assertEquals(OpsError.NOT_FOUND, assertThrows(OpsException.class,
                () -> submissions.detail(submitted.id(), "mall-b", "same")).getError());
    }

    @Test
    void repeatedApprovalKeepsTheFirstApprovedRecordAndBlocksOverlappingPromotion() {
        long first = publish();
        long second = publish();
        var submitted = write(() -> submissions.submit(first, "mall-a", "shop", "actor", "sku", new BigDecimal("9.90")));
        var competing = write(() -> submissions.submit(second, "mall-a", "shop", "actor", "sku", new BigDecimal("8.90")));
        assertEquals(CampaignSubmission.Status.APPROVED, write(() -> submissions.review(submitted.id(), 9, true, null)).status());
        assertEquals(CampaignSubmission.Status.APPROVED, write(() -> submissions.review(submitted.id(), 9, true, null)).status());
        assertEquals(OpsError.CONFLICT, assertThrows(OpsException.class,
                () -> write(() -> submissions.review(competing.id(), 9, true, null))).getError());
        assertEquals(CampaignSubmission.Status.PENDING, submissions.detail(competing.id()).status());
    }

    @Test
    void unknownPublicationCanBeReconciledAndEndingMakesTheItemOffline() {
        long campaignId = publish();
        var submitted = write(() -> submissions.submit(campaignId, "mall-a", "shop", "actor", "sku", new BigDecimal("9.90")));
        write(() -> submissions.review(submitted.id(), 9, true, null));
        when(product.publish(eq(submitted.id()), any())).thenThrow(new OpsException(OpsError.CORE_WRITE_UNCERTAIN)).thenReturn(700L);
        jdbc.update("update ops_campaign set start_time=? where id=?", Timestamp.from(now.minusSeconds(1)), campaignId);
        transaction.executeWithoutResult(status -> submissions.reconcile(submitted.id()));
        assertEquals(CampaignSubmission.Status.APPROVED, submissions.detail(submitted.id()).status());
        jdbc.update("update ops_campaign_submission set retry_after=null where id=?", submitted.id());
        transaction.executeWithoutResult(status -> submissions.reconcile(submitted.id()));
        assertEquals(700L, submissions.detail(submitted.id()).activityId());
        write(() -> campaigns.changeStatus(9, campaignId, Campaign.Status.ENDED));
        transaction.executeWithoutResult(status -> submissions.reconcile(submitted.id()));
        assertEquals(CampaignSubmission.Status.OFFLINE, submissions.detail(submitted.id()).status());
    }

    @Test
    void expiredCampaignStopsShowingAsPublished() {
        long campaignId = publish();
        jdbc.update("update ops_campaign set end_time=? where id=?", Timestamp.from(now.minusSeconds(1)), campaignId);
        submissions.due();
        assertEquals(Campaign.Status.ENDED, campaigns.detail(campaignId).status());
    }

    private long publish() {
        var draft = new Campaign.Draft("双十一", List.of("mall-a", "mall-b"), now.minusSeconds(60), now.plusSeconds(120),
                now.plusSeconds(180), now.plusSeconds(600), 2, 30, "");
        long id = write(() -> campaigns.save(9, null, draft)).id();
        return write(() -> campaigns.changeStatus(9, id, Campaign.Status.PUBLISHED)).id();
    }

    private <T> T write(Supplier<T> supplier) {
        return transaction.execute(status -> supplier.get());
    }
}
