package groupbuy.ops;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.cases.shop.onboarding.IShopMembershipCaseService;
import groupbuy.ops.cases.activity.campaign.MallCampaignCaseService;
import groupbuy.ops.domain.account.merchant.model.valobj.AccountRoleEnum;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.*;
import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuEnforcementPort;
import groupbuy.ops.domain.activity.campaign.adapter.port.ICampaignCorePort;
import groupbuy.ops.domain.activity.campaign.adapter.port.ICampaignCorePort.Published;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.mall.catalog.adapter.port.AudienceTagValidationPort;
import groupbuy.ops.domain.shop.onboarding.adapter.port.IShopMallStatusPort;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.domain.shop.onboarding.model.valobj.AuthorizedShopVO;
import groupbuy.ops.infrastructure.adapter.repository.MallCampaignRepository;
import groupbuy.ops.infrastructure.dao.ICampaignDao;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** 用真实 Mapper 和事务验证商城授权、报名审核及发布补偿。 */
class MallCampaignWorkflowIntegrationTest {
    private static final String MALL = "mall-a";
    private static final MerchantIdentityVO OWNER = new MerchantIdentityVO(11, null, AccountRoleEnum.MALL_DEVELOPER);
    private static final MerchantIdentityVO REVIEWER = new MerchantIdentityVO(12, null, AccountRoleEnum.MERCHANT);
    private static final MerchantIdentityVO SHOPPER = new MerchantIdentityVO(13, null, AccountRoleEnum.MERCHANT);
    private static final Offer OFFER = new Offer("bean", Play.TIERED, 30, List.of(
            new Tier(2, Strategy.N, new BigDecimal("40.00"), null),
            new Tier(4, Strategy.MJ, new BigDecimal("20.00"), new BigDecimal("50.00"))));
    private static final Rules RULES = new Rules(List.of(Play.ORDINARY, Play.TIERED), List.of(Strategy.N, Strategy.MJ),
            2, 8, 10, 60);
    private final MallGameplayRepository gameplay = mock(MallGameplayRepository.class);
    private final ShopSkuPort catalog = mock(ShopSkuPort.class);
    private final CampaignSkuEnforcementPort enforcement = mock(CampaignSkuEnforcementPort.class);
    private final AudienceTagValidationPort audienceTags = mock(AudienceTagValidationPort.class);
    private final ICampaignCorePort core = mock(ICampaignCorePort.class);
    private JdbcTemplate jdbc;
    private TransactionTemplate policyTransaction;
    private MallCampaignCaseService service;

    @BeforeEach
    void setup() throws Exception {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(dataSource);
        prepareSchema();
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setMapperLocations(new ClassPathResource("mybatis/mapper/ops_mall_campaign_mapper.xml"));
        var dao = new SqlSessionTemplate(factory.getObject()).getMapper(ICampaignDao.class);
        var shops = mock(IShopMembershipCaseService.class);
        when(shops.requireActiveShop(SHOPPER, 100)).thenReturn(new AuthorizedShopVO(100, MALL, "shop-a", "咖啡店"));
        when(shops.requireActiveShop(SHOPPER, 101)).thenReturn(new AuthorizedShopVO(101, MALL, "shop-b", "茶叶店"));
        var malls = mock(IShopMallStatusPort.class);
        when(malls.isEnabled(MALL)).thenReturn(true);
        var transactions = new DataSourceTransactionManager(dataSource);
        policyTransaction = new TransactionTemplate(transactions);
        allow(MallGameplay.ALL);
        service = new MallCampaignCaseService(new MallCampaignRepository(dao, new ObjectMapper()), core, shops, malls,
                transactions, gameplay, catalog, enforcement, audienceTags);
    }

    @Test
    void assignsReviewIndependentlyAndOnlyAllowsOnePublishedPeriod() {
        assertThat(service.access(OWNER)).containsExactly(new Access(MALL, true, true, true));
        service.saveGrant(OWNER, MALL, new Grant(REVIEWER.accountId(), false, true));
        assertThat(service.access(REVIEWER)).containsExactly(new Access(MALL, false, true, false));
        assertThat(service.grants(OWNER, MALL, 0, 20)).containsExactly(new Grant(REVIEWER.accountId(), false, true));

        long one = service.create(OWNER, MALL, draft()).id();
        long two = service.create(OWNER, MALL, draft()).id();
        assertThatThrownBy(() -> service.publish(REVIEWER, MALL, one))
                .isInstanceOf(MerchantException.class);
        assertThat(service.publish(OWNER, MALL, one).status()).isEqualTo(CampaignStatus.PUBLISHED);
        assertThatThrownBy(() -> service.publish(OWNER, MALL, two)).hasMessageContaining("时间不能重叠");
        assertThatThrownBy(() -> service.listForMall(OWNER, "mall-b", 0, 20)).isInstanceOf(MerchantException.class);
    }

    @Test
    void currentGameplayIsCheckedBeforeApprovingPendingSku() {
        long campaignId = service.create(OWNER, MALL, draft()).id();
        service.publish(OWNER, MALL, campaignId);
        Submission previouslyApproved = service.submit(SHOPPER, 100, campaignId, OFFER);
        service.review(OWNER, MALL, campaignId, previouslyApproved.id(), true, null);
        Submission pending = service.submit(SHOPPER, 101, campaignId, OFFER);
        allow(MallGameplay.parse(List.of("ORDINARY")));

        assertThatThrownBy(() -> service.review(OWNER, MALL, campaignId, pending.id(), true, null))
                .isInstanceOf(MerchantException.class).hasMessageContaining("当前商城未开放");
        assertThat(service.shopSubmissions(SHOPPER, 101, campaignId, 0, 20).get(0).status())
                .isEqualTo(SubmissionStatus.PENDING);
        assertThat(service.shopSubmissions(SHOPPER, 100, campaignId, 0, 20).get(0).status())
                .isEqualTo(SubmissionStatus.APPROVED);
        assertThat(service.publish(OWNER, MALL, campaignId).status()).isEqualTo(CampaignStatus.PUBLISHED);
    }

    @Test
    void campaignEditorOptionsRequirePublishAccessToSelectedMall() {
        var policy = new MallGameplay(3, 16);
        when(gameplay.effective(MALL)).thenReturn(policy);
        service.saveGrant(OWNER, MALL, new Grant(REVIEWER.accountId(), false, true));

        assertThat(service.options(OWNER, MALL)).isEqualTo(policy);
        assertThatThrownBy(() -> service.options(REVIEWER, MALL)).isInstanceOf(MerchantException.class);
        assertThatThrownBy(() -> service.options(OWNER, "mall-b")).isInstanceOf(MerchantException.class);
        verify(gameplay, times(1)).effective(MALL);
        verify(gameplay, never()).effective("mall-b");
    }

    @Test
    void discountRestrictionAppliesToDraftsSubmissionsAndApprovals() {
        long publishedId = service.create(OWNER, MALL, draft()).id();
        service.publish(OWNER, MALL, publishedId);
        Submission approved = service.submit(SHOPPER, 100, publishedId, OFFER);
        service.review(OWNER, MALL, publishedId, approved.id(), true, null);
        Submission pending = service.submit(SHOPPER, 101, publishedId, OFFER);
        long draftId = service.create(OWNER, MALL, draft()).id();

        allow(new MallGameplay(15, 16));

        assertThatThrownBy(() -> service.create(OWNER, MALL, draft())).hasMessageContaining("优惠方式");
        assertThatThrownBy(() -> service.edit(OWNER, MALL, draftId, draft())).hasMessageContaining("优惠方式");
        assertThatThrownBy(() -> service.publish(OWNER, MALL, draftId)).hasMessageContaining("优惠方式");
        assertThatThrownBy(() -> service.submit(SHOPPER, 101, publishedId, OFFER)).hasMessageContaining("优惠方式");
        assertThatThrownBy(() -> service.review(OWNER, MALL, publishedId, pending.id(), true, null))
                .hasMessageContaining("优惠方式");
        assertThat(service.review(OWNER, MALL, publishedId, pending.id(), false, "请调整优惠方式").status())
                .isEqualTo(SubmissionStatus.REJECTED);
        assertThat(service.mallSubmissions(OWNER, MALL, publishedId, 0, 20))
                .anyMatch(row -> row.id() == approved.id() && row.status() == SubmissionStatus.APPROVED);
        assertThat(service.publish(OWNER, MALL, publishedId).status()).isEqualTo(CampaignStatus.PUBLISHED);
    }

    @Test
    void configuredStoreRestrictionAppliesToLegacyCampaignSubmissionAndApproval() {
        long campaignId = service.create(OWNER, MALL, draft()).id();
        service.publish(OWNER, MALL, campaignId);
        Submission pending = service.submit(SHOPPER, 100, campaignId, OFFER);
        when(catalog.verifyIfConfigured(eq(MALL), eq("shop-a"), eq(List.of(OFFER.goodsId()))))
                .thenReturn(Optional.of(new ShopSkuPort.Verification("ACTIVE", List.of(), List.of("ORDINARY"),
                        null, null, Instant.now())));

        assertThatThrownBy(() -> service.submit(SHOPPER, 100, campaignId, OFFER))
                .isInstanceOf(MerchantException.class).hasMessageContaining("商城未向该店铺开放");
        assertThatThrownBy(() -> service.review(OWNER, MALL, campaignId, pending.id(), true, null))
                .isInstanceOf(MerchantException.class).hasMessageContaining("商城未向该店铺开放");
        assertThat(service.shopSubmissions(SHOPPER, 100, campaignId, 0, 20).get(0).status())
                .isEqualTo(SubmissionStatus.PENDING);
    }

    @Test
    void platformSkuBanBlocksSubmissionAndApprovalThroughTheLegacyChannel() {
        long campaignId = service.create(OWNER, MALL, draft()).id();
        service.publish(OWNER, MALL, campaignId);
        var pending = service.submit(SHOPPER, 100, campaignId, OFFER);
        when(enforcement.isCampaignSkuTakenDown(MALL, "shop-a", campaignId, "bean")).thenReturn(true);

        assertThatThrownBy(() -> service.review(OWNER, MALL, campaignId, pending.id(), true, null))
                .isInstanceOf(MerchantException.class).hasMessageContaining("已被平台下架");
        assertThatThrownBy(() -> service.submit(SHOPPER, 100, campaignId, OFFER))
                .isInstanceOf(MerchantException.class).hasMessageContaining("已被平台下架");
        assertThat(service.mallSubmissions(OWNER, MALL, campaignId, 0, 20).get(0).status())
                .isEqualTo(SubmissionStatus.PENDING);
    }

    private void allow(MallGameplay policy) {
        when(gameplay.withCurrent(eq(MALL), any()))
                .thenAnswer(call -> policyTransaction.execute(status ->
                        call.<Function<MallGameplay, ?>>getArgument(1).apply(policy)));
    }

    @Test
    void reviewsWholeProductRetriesPublicationAndConfirmsShopOffline() {
        service.saveGrant(OWNER, MALL, new Grant(REVIEWER.accountId(), false, true));
        long id = service.create(OWNER, MALL, draft()).id();
        service.publish(OWNER, MALL, id);
        Submission application = service.submit(SHOPPER, 100, id, OFFER);
        assertThat(application.status()).isEqualTo(SubmissionStatus.PENDING);
        assertThat(service.shopSubmissions(SHOPPER, 101, id, 0, 20)).isEmpty();
        assertThat(service.review(REVIEWER, MALL, id, application.id(), true, null).offer()).isEqualTo(OFFER);
        assertThatThrownBy(() -> service.submit(SHOPPER, 100, id, OFFER)).hasMessageContaining("不可重新提交");

        jdbc.update("UPDATE ops_campaign SET start_time = ? WHERE id = ?", Timestamp.from(Instant.now().minusSeconds(1)), id);
        when(core.publish(any(), any())).thenReturn(new Published(null, "核心超时", true), new Published(99L, null, false));
        service.advance();
        assertThat(service.shopSubmissions(SHOPPER, 100, id, 0, 20).get(0).status()).isEqualTo(SubmissionStatus.APPROVED);

        jdbc.update("UPDATE ops_campaign_submission SET retry_after = NULL WHERE id = ?", application.id());
        service.advance();
        assertThat(service.shopSubmissions(SHOPPER, 100, id, 0, 20).get(0).activityId()).isEqualTo(99L);
        doThrow(new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE)).doNothing().when(core).offline(anyLong());

        assertThatThrownBy(() -> service.shopOffline(SHOPPER, 101, id, application.id())).isInstanceOf(MerchantException.class);
        assertThatThrownBy(() -> service.shopOffline(SHOPPER, 100, id, application.id())).hasMessageContaining("下架结果暂未确认");
        Submission offline = service.shopOffline(SHOPPER, 100, id, application.id());
        assertThat(offline.status()).isEqualTo(SubmissionStatus.OFFLINE);
        assertThat(offline.needsOffline()).isFalse();
        verify(core, times(2)).offline(application.id());
    }

    @Test
    void expiresPendingAuditAndAllowsApprovedShopWithdrawalBeforeOpening() {
        long id = service.create(OWNER, MALL, draft()).id();
        service.publish(OWNER, MALL, id);
        Submission approved = service.submit(SHOPPER, 100, id, OFFER);
        service.review(OWNER, MALL, id, approved.id(), true, null);
        assertThat(service.withdraw(SHOPPER, 100, id, approved.id()).status()).isEqualTo(SubmissionStatus.WITHDRAWN);
        Submission pending = service.submit(SHOPPER, 101, id, OFFER);
        jdbc.update("UPDATE ops_campaign SET start_time = ? WHERE id = ?", Timestamp.from(Instant.now().minusSeconds(1)), id);
        service.advance();
        assertThat(service.mallSubmissions(OWNER, MALL, id, 0, 20)).anyMatch(row ->
                row.id() == pending.id() && row.status() == SubmissionStatus.AUDIT_TIMEOUT);
        verify(core, never()).publish(any(), any());
    }

    @Test
    void storesEditsAndFreezesTheCampaignCustomerRuleAtPublication() throws Exception {
        var historical = new ObjectMapper().readValue("""
                {"plays":["OLD_BRINGS_NEW"],"strategies":["N"],
                 "minPeople":2,"maxPeople":8,"minMinutes":10,"maxMinutes":60}
                """, Rules.class);
        assertThat(historical.customerNewDays()).isEqualTo(7);
        assertThat(historical.customerMaxCompletedOrders()).isEqualTo(3);
        var original = draft();
        long campaignId = service.create(OWNER, MALL, withCustomerRule(original, 14, 1)).id();
        var saved = service.detailForMall(OWNER, MALL, campaignId).draft().rules();
        assertThat(saved.customerNewDays()).isEqualTo(14);
        assertThat(saved.customerMaxCompletedOrders()).isEqualTo(1);
        assertThatThrownBy(() -> service.edit(OWNER, MALL, campaignId, withCustomerRule(original, 0, -1)))
                .isInstanceOf(MerchantException.class).hasMessageContaining("注册天数");
        service.edit(OWNER, MALL, campaignId, withCustomerRule(original, 10, 0));
        service.publish(OWNER, MALL, campaignId);
        assertThatThrownBy(() -> service.edit(OWNER, MALL, campaignId, withCustomerRule(original, 15, 2)))
                .isInstanceOf(MerchantException.class).hasMessageContaining("发布后只能修改活动展示内容");
        var published = service.detailForMall(OWNER, MALL, campaignId).draft().rules();
        assertThat(published.customerNewDays()).isEqualTo(10);
        assertThat(published.customerMaxCompletedOrders()).isZero();
    }

    @Test
    void verifiesAudienceTagAgainAtPublishAndFreezesTheSelection() {
        var draft = withAudienceTag(draft(), "gold-member");
        long campaignId = service.create(OWNER, MALL, draft).id();
        verify(audienceTags).validate(MALL, List.of("gold-member"), false, false);
        assertThat(service.detailForMall(OWNER, MALL, campaignId).draft().rules().requiredAudienceTagId())
                .isEqualTo("gold-member");
        doThrow(new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "标签已停用"))
                .doNothing().when(audienceTags).validate(MALL, List.of("gold-member"), false, true);
        assertThatThrownBy(() -> service.publish(OWNER, MALL, campaignId)).hasMessageContaining("标签已停用");
        assertThat(service.publish(OWNER, MALL, campaignId).draft().rules().requiredAudienceTagId())
                .isEqualTo("gold-member");
        assertThatThrownBy(() -> service.edit(OWNER, MALL, campaignId, withAudienceTag(draft, "silver-member")))
                .hasMessageContaining("发布后只能修改活动展示内容");
    }

    @Test
    void loadsMultipleTagsValidatesEachAtPublishAndFreezesTheMatchMode() {
        var original = draft();
        var configured = withAudienceTags(original, List.of("silver-member", "gold-member"), "ALL");
        long campaignId = service.create(OWNER, MALL, configured).id();
        var saved = service.detailForMall(OWNER, MALL, campaignId).draft().rules();
        assertThat(saved.requiredAudienceTagIds()).containsExactly("gold-member", "silver-member");
        assertThat(saved.audienceTagMatchMode()).isEqualTo("ALL");
        assertThatThrownBy(() -> service.edit(OWNER, MALL, campaignId, original, false))
                .hasMessageContaining("请明确提交活动人群标签");
        doThrow(new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "银卡标签已停用"))
                .doNothing().when(audienceTags).validate(MALL, List.of("gold-member", "silver-member"), false, true);
        assertThatThrownBy(() -> service.publish(OWNER, MALL, campaignId)).hasMessageContaining("银卡标签已停用");
        assertThat(service.publish(OWNER, MALL, campaignId).draft().rules().audienceTagMatchMode()).isEqualTo("ALL");
        verify(audienceTags, times(2)).validate(MALL, List.of("gold-member", "silver-member"), false, true);
        assertThatThrownBy(() -> service.edit(OWNER, MALL, campaignId,
                withAudienceTags(original, List.of("gold-member", "silver-member"), "ANY")))
                .hasMessageContaining("发布后只能修改活动展示内容");
    }

    @Test
    void persistsAndPublishesTagRulesLargerThanThePreviousTextColumn() {
        var ids = IntStream.range(0, 1024)
                .mapToObj(index -> "tag-%04d-%s".formatted(index, "a".repeat(55))).toList();
        long campaignId = service.create(OWNER, MALL, withAudienceTags(draft(), ids, "ALL")).id();

        var stored = jdbc.queryForObject("SELECT campaign_rules FROM ops_campaign WHERE id = ?",
                String.class, campaignId);
        assertThat(stored).hasSizeGreaterThan(65535);
        var published = service.publish(OWNER, MALL, campaignId).draft().rules();
        assertThat(published.requiredAudienceTagIds()).isEqualTo(ids);
        assertThat(published.audienceTagMatchMode()).isEqualTo("ALL");
    }

    private static Draft withAudienceTags(Draft template, List<String> ids, String mode) {
        return new Draft(template.name(), template.description(), template.enrollStart(), template.enrollEnd(),
                template.startAt(), template.endAt(), new Rules(RULES.plays(), RULES.strategies(), RULES.minPeople(),
                RULES.maxPeople(), RULES.minMinutes(), RULES.maxMinutes(), null, null, null, ids, mode));
    }

    private static Draft withAudienceTag(Draft template, String tagId) {
        return new Draft(template.name(), template.description(), template.enrollStart(), template.enrollEnd(),
                template.startAt(), template.endAt(), new Rules(RULES.plays(), RULES.strategies(), RULES.minPeople(),
                RULES.maxPeople(), RULES.minMinutes(), RULES.maxMinutes(), null, null, tagId));
    }

    private static Draft withCustomerRule(Draft template, int days, int orders) {
        return new Draft(template.name(), template.description(), template.enrollStart(), template.enrollEnd(),
                template.startAt(), template.endAt(),
                new Rules(List.of(Play.OLD_BRINGS_NEW), List.of(Strategy.N), 2, 8, 10, 60, days, orders));
    }

    private Draft draft() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return new Draft("商城咖啡大促", "活动说明", now.minusSeconds(20), now.plusSeconds(120),
                now.plusSeconds(180), now.plusSeconds(480), RULES);
    }

    private void prepareSchema() {
        jdbc.execute("""
                CREATE TABLE ops_mall_application (
                  applicant_source VARCHAR(16), applicant_id VARCHAR(64), mall_id VARCHAR(32), status VARCHAR(16)
                )
                """);
        jdbc.update("INSERT INTO ops_mall_application VALUES ('MERCHANT', '11', 'mall-a', 'OPENED')");
        jdbc.execute("CREATE TABLE merchant_account (id BIGINT PRIMARY KEY)");
        jdbc.update("INSERT INTO merchant_account (id) VALUES (11), (12), (13)");
        jdbc.execute("CREATE TABLE ops_mall_campaign_grant (mall_id VARCHAR(32), account_id BIGINT, "
                + "can_publish TINYINT, can_review TINYINT, PRIMARY KEY (mall_id, account_id))");
        jdbc.execute("CREATE TABLE ops_mall_campaign_guard (mall_id VARCHAR(32) PRIMARY KEY)");
        jdbc.execute("""
                CREATE TABLE ops_campaign (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY, mall_id VARCHAR(32), name VARCHAR(100), rules VARCHAR(2000),
                  registration_start TIMESTAMP(3), registration_end TIMESTAMP(3), start_time TIMESTAMP(3),
                  end_time TIMESTAMP(3), target_count INT, valid_minutes INT, campaign_rules CLOB, status VARCHAR(16)
                )
                """);
        jdbc.execute("""
                CREATE TABLE ops_campaign_submission (
                  id BIGINT AUTO_INCREMENT PRIMARY KEY, campaign_id BIGINT, mall_id VARCHAR(32), merchant_id VARCHAR(64),
                  goods_id VARCHAR(64), submitter_id VARCHAR(64), status VARCHAR(16), reason VARCHAR(500), activity_id BIGINT,
                  retry_after TIMESTAMP(3), shop_account_id BIGINT, offer_json VARCHAR(4000), needs_offline TINYINT DEFAULT 0,
                  UNIQUE (campaign_id, mall_id, merchant_id, goods_id)
                )
                """);
    }
}
