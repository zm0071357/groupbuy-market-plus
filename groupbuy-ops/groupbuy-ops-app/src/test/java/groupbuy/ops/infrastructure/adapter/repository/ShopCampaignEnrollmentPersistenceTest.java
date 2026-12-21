package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.infrastructure.dao.ShopCampaignEnrollmentDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static groupbuy.ops.domain.campaign.ShopCampaignEnrollmentModels.*;
import static org.junit.jupiter.api.Assertions.*;

class ShopCampaignEnrollmentPersistenceTest {
    @Test
    void approvedReservationIsScopedAndReleasedOnlyOnWithdrawOrConfirmedShutdown() throws Exception {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE ops_campaign (
                    id BIGINT, mall_id VARCHAR(32), name VARCHAR(100), status VARCHAR(20),
                    start_time TIMESTAMP, end_time TIMESTAMP, rules VARCHAR(100),
                    registration_start TIMESTAMP, registration_end TIMESTAMP, campaign_rules VARCHAR(500)
                )
                """);
        jdbc.execute("""
                CREATE TABLE ops_campaign_submission (mall_id VARCHAR(32), campaign_id BIGINT,
                    merchant_id VARCHAR(128), goods_id VARCHAR(32), status VARCHAR(20), needs_offline INT)
                """);
        jdbc.execute("""
                CREATE TABLE ops_shop_sso_association (mall_id VARCHAR(32), merchant_id VARCHAR(36),
                    external_shop_id VARCHAR(128))
                """);
        jdbc.execute("""
                CREATE TABLE ops_shop_campaign_enrollment (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY, mall_id VARCHAR(32), campaign_id BIGINT,
                    merchant_id VARCHAR(36), external_shop_id VARCHAR(128), shop_name VARCHAR(128),
                    sku_id VARCHAR(32), goods_name VARCHAR(128), start_at TIMESTAMP, end_at TIMESTAMP,
                    version BIGINT, status VARCHAR(24), review_status VARCHAR(16), ever_approved BOOLEAN DEFAULT FALSE,
                    approved_offer VARCHAR(4000), pending_offer VARCHAR(4000), reason VARCHAR(500), review_reason VARCHAR(500),
                    publication_id VARCHAR(36), activity_id VARCHAR(24), next_attempt_at TIMESTAMP, submitted_at TIMESTAMP,
                    UNIQUE (mall_id, campaign_id, merchant_id, sku_id)
                )
                """);
        jdbc.update("""
                INSERT INTO ops_campaign (id, mall_id, name, status, start_time, end_time)
                VALUES (1,'mall-a','年货节','PUBLISHED',TIMESTAMP '2027-01-08 10:00:00',TIMESTAMP '2027-01-08 18:00:00')
                """);
        jdbc.update("INSERT INTO ops_shop_sso_association VALUES ('mall-a','shop-a','external-a')");
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/shop_campaign_enrollment_mapper.xml"),
                new ClassPathResource("mybatis/mapper/ops_mall_campaign_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(ShopCampaignEnrollmentDao.class);
        var repo = new ShopCampaignEnrollmentRepositoryAdapter(dao, new ObjectMapper().findAndRegisterModules());

        Instant start = Instant.parse("2027-01-08T10:00:00Z");
        Instant end = start.plusSeconds(8 * 3600);
        Instant submitted = start.minusSeconds(300);
        var quote = new PriceSnapshot(new EnrollmentInput("tea", "ORDINARY", 60,
                List.of(new PriceTier(5, new BigDecimal("79"), null, "N", new BigDecimal("79"), null)), null),
                new BigDecimal("100"), "茶", submitted);
        repo.insert(new Enrollment(0, 1, "mall-a", "shop-a", "external-a", "青禾", "tea", "茶", start, end,
                1, Status.PENDING, ReviewStatus.PENDING, null, quote, null, null, null, null, start, submitted, "年货节"));
        var pending = repo.findSku("mall-a", "shop-a", 1, "tea").orElseThrow();
        assertFalse(repo.hasReservation("mall-a", "shop-a", "tea", start, end));
        assertTrue(repo.replace(pending, pending.approve("idempotent", submitted)));
        var approved = repo.find("mall-a", "shop-a", 1, pending.id()).orElseThrow();
        assertEquals("年货节", approved.campaignName());
        assertEquals(quote, approved.approved());
        assertFalse(repo.replace(pending, pending.withdraw()));
        assertTrue(repo.hasReservation("mall-a", "shop-a", "tea", start.plusSeconds(60), end.plusSeconds(60)));
        assertFalse(repo.hasReservation("mall-a", "shop-a", "tea", end, end.plusSeconds(60)));
        assertFalse(repo.hasReservation("mall-a", "shop-b", "tea", start, end));
        assertFalse(repo.hasReservation("mall-b", "shop-a", "tea", start, end));
        assertTrue(repo.find("mall-b", "shop-a", 1, pending.id()).isEmpty());
        assertTrue(repo.replace(approved, approved.withdraw()));
        assertFalse(repo.hasReservation("mall-a", "shop-a", "tea", start, end));
        var withdrawn = repo.findSku("mall-a", "shop-a", 1, "tea").orElseThrow();
        assertTrue(repo.replace(withdrawn, withdrawn.propose(quote, submitted)));
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "SELECT ever_approved FROM ops_shop_campaign_enrollment WHERE id = ?", Boolean.class, pending.id()));
        jdbc.update("INSERT INTO ops_campaign_submission VALUES ('mall-a',1,'external-a','tea','APPROVED',0)");
        assertTrue(repo.hasReservation("mall-a", "shop-a", "tea", start, end));
    }
}
