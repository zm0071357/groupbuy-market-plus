package groupbuy.ops.infrastructure.adapter.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.infrastructure.dao.OperationsWorkbenchDao;
import groupbuy.ops.infrastructure.dao.ShopSsoAssociationDao;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OperationsWorkbenchPersistenceTest {
    @Test
    void oldestQueueAndHiddenDraftsFollowTrustedDatabaseScope() throws Exception {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE ops_mall_application (id BIGINT PRIMARY KEY, name VARCHAR(100), contact_name VARCHAR(100), status VARCHAR(30), updated_at TIMESTAMP)");
        jdbc.execute("""
                INSERT INTO ops_mall_application VALUES
                (320, '后提交', '乙', 'PENDING_REVIEW', TIMESTAMP '2026-12-21 10:00:00'),
                (154, '先提交', '甲', 'PENDING_REVIEW', TIMESTAMP '2026-12-21 09:00:00'),
                (156, '同时提交', '丙', 'PENDING_REVIEW', TIMESTAMP '2026-12-21 09:00:00'),
                (876, '待登记', '丁', 'PENDING_ACTIVATION', TIMESTAMP '2026-12-21 09:00:00')
                """);
        jdbc.execute("""
                CREATE TABLE ops_shop_sso_association (
                    mall_id VARCHAR(32), external_shop_id VARCHAR(128),
                    workbench_shop_name VARCHAR(128), first_access_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    PRIMARY KEY (mall_id, external_shop_id)
                )
                """);
        jdbc.execute("""
                CREATE TABLE ops_shop_daily_activity (
                    id VARCHAR(36), mall_id VARCHAR(32), merchant_id VARCHAR(64), version BIGINT, status VARCHAR(30),
                    goods_name VARCHAR(128), original_price DECIMAL(10,2), spec_json VARCHAR(1200),
                    activity_id VARCHAR(32), reason VARCHAR(80), publication_id VARCHAR(36), start_at TIMESTAMP, end_at TIMESTAMP
                )
                """);
        jdbc.execute("""
                INSERT INTO ops_shop_daily_activity VALUES
                ('own','mall-a','shop-a',1,'SCHEDULED','茶',100,'{}',NULL,NULL,'pub',TIMESTAMP '2027-01-01 10:00:00',TIMESTAMP '2027-01-02 10:00:00'),
                ('private','mall-a','shop-a',1,'DRAFT','茶',100,'{}',NULL,NULL,NULL,TIMESTAMP '2027-01-01 10:00:00',TIMESTAMP '2027-01-02 10:00:00'),
                ('other','mall-b','shop-a',1,'SCHEDULED','茶',100,'{}',NULL,NULL,'otherpub',TIMESTAMP '2027-01-01 10:00:00',TIMESTAMP '2027-01-02 10:00:00')
                """);
        jdbc.execute("""
                INSERT INTO ops_shop_sso_association VALUES
                ('mall-a','shop-a','青禾',TIMESTAMP '2026-12-21 09:00:00'),
                ('mall-b','shop-a','白露',TIMESTAMP '2026-12-21 10:00:00')
                """);
        jdbc.execute("""
                CREATE TABLE ops_campaign (id BIGINT, mall_id VARCHAR(32), name VARCHAR(100), status VARCHAR(30),
                    start_time TIMESTAMP, end_time TIMESTAMP)
                """);
        jdbc.execute("""
                CREATE TABLE ops_campaign_submission (id BIGINT, campaign_id BIGINT, mall_id VARCHAR(32), merchant_id VARCHAR(64),
                    goods_id VARCHAR(64), status VARCHAR(30), activity_id BIGINT, needs_offline INT, reason VARCHAR(128))
                """);
        jdbc.execute("""
                INSERT INTO ops_campaign VALUES (9,'mall-a','年货节','PUBLISHED',TIMESTAMP '2026-12-20 10:00:00',TIMESTAMP '2026-12-25 10:00:00'),
                    (8,'mall-a','店铺看不到的草稿','DRAFT',TIMESTAMP '2026-12-20 10:00:00',TIMESTAMP '2026-12-25 10:00:00')
                """);
        jdbc.execute("""
                INSERT INTO ops_campaign_submission VALUES (1,9,'mall-a','shop-a','sku-1','ACTIVE',91,0,NULL),
                    (2,9,'mall-a','shop-a','sku-2','APPROVED',NULL,0,NULL), (3,9,'mall-a','b','sku-3','PENDING',NULL,0,NULL),
                    (4,9,'mall-b','shop-a','sku-4','ACTIVE',92,0,NULL), (5,9,'mall-a','c','sku-5','WITHDRAWN',NULL,0,NULL)
                """);
        jdbc.execute("""
                CREATE TABLE ops_shop_campaign_enrollment (id BIGINT, campaign_id BIGINT, mall_id VARCHAR(32),
                    external_shop_id VARCHAR(128), sku_id VARCHAR(32), status VARCHAR(30), activity_id VARCHAR(24),
                    ever_approved BOOLEAN, merchant_id VARCHAR(128), shop_name VARCHAR(128), reason VARCHAR(128))
                """);
        jdbc.execute("""
                INSERT INTO ops_shop_campaign_enrollment VALUES
                    (21,9,'mall-a','shop-a','sku-1','ACTIVE','91',TRUE,'shop-a','青禾',NULL),
                    (22,9,'mall-a','new-shop','sku-8','ACTIVE','97',TRUE,'new-shop','谷雨',NULL),
                    (23,9,'mall-a','another','sku-9','PENDING',NULL,FALSE,'another','立夏',NULL)
                """);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/operations_workbench_mapper.xml"),
                new ClassPathResource("mybatis/mapper/ShopSsoAssociationMapper.xml"));
        var template = new SqlSessionTemplate(factory.getObject());
        var associations = template.getMapper(ShopSsoAssociationDao.class);
        var dao = template.getMapper(OperationsWorkbenchDao.class);
        assertFalse(associations.exists("mall-c", "shop-a"));
        associations.insertIfAbsent("mall-c", "shop-a");
        assertTrue(associations.exists("mall-c", "shop-a"));
        var firstAccess = jdbc.queryForObject(
                "SELECT first_access_at FROM ops_shop_sso_association WHERE mall_id = 'mall-a' AND external_shop_id = 'shop-a'",
                java.sql.Timestamp.class);
        associations.insertIfAbsent("mall-a", "shop-a");
        assertEquals(firstAccess, jdbc.queryForObject(
                "SELECT first_access_at FROM ops_shop_sso_association WHERE mall_id = 'mall-a' AND external_shop_id = 'shop-a'",
                java.sql.Timestamp.class));
        var repo = new OperationsWorkbenchRepositoryAdapter(dao, new ObjectMapper().findAndRegisterModules());
        assertEquals(3L, repo.inbox().pendingReview());
        assertEquals(1L, repo.inbox().pendingActivation());
        var first = repo.queue("PENDING_REVIEW", null, null, 1).get(0);
        assertEquals("154", first.id());
        assertEquals(List.of("156", "320"), repo.queue("PENDING_REVIEW", first.queuedAt(), 154L, 20)
                .stream().map(item -> item.id()).toList());
        assertEquals(List.of("own"), dao.daily("mall-a", null, "CURRENT", Instant.parse("2026-12-21T10:00:00Z"), null, null, 0, 10)
                .stream().map(row -> row.id()).toList());
        assertNull(dao.publishedDaily("mall-a", "private"));
        assertNull(dao.publishedDaily("mall-a", "other"));
        assertEquals("青禾", repo.shops("mall-a", 0, 10).get(0).shopName());
        assertEquals("白露", repo.shops("mall-b", 0, 10).get(0).shopName());
        assertEquals("shop-a", repo.shops("mall-a", 0, 10).get(0).merchantId());
        repo.saveShopName("mall-b", "shop-a", "白露新店");
        assertEquals("青禾", repo.shops("mall-a", 0, 10).get(0).shopName());
        assertEquals("白露新店", repo.shops("mall-b", 0, 10).get(0).shopName());
        assertEquals(1, repo.shops("mall-a", 0, 10).size());
        var submissions = repo.submissions("mall-a", 9, "shop-a", null, 0, 20);
        assertEquals(3, submissions.size());
        assertTrue(submissions.stream().allMatch(row -> "青禾".equals(row.shopName())));
        var campaigns = repo.campaigns("mall-a", null, Instant.parse("2026-12-21T10:00:00Z"), 0, 20);
        assertEquals(1, campaigns.size());
        assertEquals(3L, campaigns.get(0).participatingShops());
        assertEquals(2L, campaigns.get(0).activeSkus());
        assertEquals(0L, repo.campaigns("mall-a", null, Instant.parse("2026-12-26T10:00:00Z"), 0, 20).get(0).activeSkus());
        jdbc.execute("""
                INSERT INTO ops_campaign_submission VALUES
                    (6,9,'mall-a','青禾','茶:礼盒','ACTIVE',93,0,NULL),
                    (7,9,'mall-a','青禾:茶','礼盒','ACTIVE',94,0,NULL)
                """);
        assertEquals(4L, repo.campaigns("mall-a", null, Instant.parse("2026-12-21T10:00:00Z"), 0, 20).get(0).activeSkus());
    }
}
