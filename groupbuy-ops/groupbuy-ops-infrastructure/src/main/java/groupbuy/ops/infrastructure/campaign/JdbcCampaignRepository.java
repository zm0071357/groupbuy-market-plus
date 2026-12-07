package groupbuy.ops.infrastructure.campaign;

import groupbuy.ops.domain.campaign.Campaign;
import groupbuy.ops.domain.campaign.CampaignRepository;
import groupbuy.ops.domain.campaign.CampaignSubmission;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 大促和商品报名的 SQL 持久化。业务服务持有大促行锁后写入。 */
@Repository
public class JdbcCampaignRepository implements CampaignRepository {
    private static final String CAMPAIGN = """
            select c.id,c.name,c.registration_start,c.registration_end,c.start_time,c.end_time,
                   c.target_count,c.valid_minutes,c.rules,c.status from ops_campaign c
            """;
    private static final String SUBMISSION = """
            select id,campaign_id,mall_id,merchant_id,goods_id,member_price,status,reason,activity_id,submitter_id
            from ops_campaign_submission
            """;
    private static final RowMapper<Campaign> READ_CAMPAIGN = (row, n) -> new Campaign(row.getLong("id"),
            new Campaign.Draft(row.getString("name"), List.of(), row.getTimestamp("registration_start").toInstant(),
                    row.getTimestamp("registration_end").toInstant(), row.getTimestamp("start_time").toInstant(),
                    row.getTimestamp("end_time").toInstant(), row.getInt("target_count"), row.getInt("valid_minutes"),
                    row.getString("rules")), Campaign.Status.valueOf(row.getString("status")));
    private static final RowMapper<CampaignSubmission> READ_SUBMISSION = (row, n) -> new CampaignSubmission(
            row.getLong("id"), row.getLong("campaign_id"), row.getString("mall_id"), row.getString("merchant_id"),
            row.getString("goods_id"), row.getBigDecimal("member_price"),
            CampaignSubmission.Status.valueOf(row.getString("status")), row.getString("reason"),
            row.getObject("activity_id", Long.class), row.getString("submitter_id"));

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcCampaignRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Campaign find(long id, boolean lock) {
        return withMalls(jdbc.query(CAMPAIGN + "where c.id=:id" + (lock ? " for update" : ""),
                Map.of("id", id), READ_CAMPAIGN)).stream().findFirst().orElse(null);
    }

    @Override
    public List<Campaign> list(long afterId, int limit, String mallId, Instant time) {
        var params = new MapSqlParameterSource("afterId", afterId).addValue("limit", limit);
        String filter = mallId == null ? "" : """
                and c.status='PUBLISHED' and c.registration_start<=:time and c.registration_end>:time
                and exists (select 1 from ops_campaign_mall m where m.campaign_id=c.id and m.mall_id=:mallId)
                """;
        if (mallId != null) params.addValue("mallId", mallId).addValue("time", Timestamp.from(time));
        return withMalls(jdbc.query(CAMPAIGN + "where c.id>:afterId " + filter + " order by c.id limit :limit",
                params, READ_CAMPAIGN));
    }

    @Override
    public long create(Campaign.Draft draft) {
        var keys = new GeneratedKeyHolder();
        jdbc.update("""
                insert into ops_campaign (name,registration_start,registration_end,start_time,end_time,
                                          target_count,valid_minutes,rules,status)
                values (:name,:registrationStart,:registrationEnd,:startTime,:endTime,:targetCount,:validMinutes,:rules,'DRAFT')
                """, draftParams(draft), keys, new String[]{"id"});
        long id = Objects.requireNonNull(keys.getKey()).longValue();
        replaceMalls(id, draft.mallIds());
        return id;
    }

    @Override
    public void update(long id, Campaign.Draft draft) {
        jdbc.update("""
                update ops_campaign set name=:name,registration_start=:registrationStart,registration_end=:registrationEnd,
                    start_time=:startTime,end_time=:endTime,target_count=:targetCount,valid_minutes=:validMinutes,rules=:rules
                where id=:id
                """, draftParams(draft).addValue("id", id));
        replaceMalls(id, draft.mallIds());
    }

    @Override
    public void updateStatus(long id, Campaign.Status status) {
        jdbc.update("update ops_campaign set status=:status where id=:id", Map.of("id", id, "status", status.name()));
    }

    @Override
    public CampaignSubmission submission(long id, boolean lock) {
        return jdbc.query(SUBMISSION + "where id=:id" + (lock ? " for update" : ""), Map.of("id", id), READ_SUBMISSION)
                .stream().findFirst().orElse(null);
    }

    @Override
    public CampaignSubmission submission(long campaignId, String mallId, String merchantId, String goodsId) {
        return jdbc.query(SUBMISSION + """
                where campaign_id=:campaignId and mall_id=:mallId and merchant_id=:merchantId and goods_id=:goodsId
                """, Map.of("campaignId", campaignId, "mallId", mallId, "merchantId", merchantId, "goodsId", goodsId),
                READ_SUBMISSION).stream().findFirst().orElse(null);
    }

    @Override
    public List<CampaignSubmission> submissions(long afterId, int limit, Long campaignId, CampaignSubmission.Status status) {
        var params = new MapSqlParameterSource("afterId", afterId).addValue("limit", limit)
                .addValue("campaignId", campaignId).addValue("status", status == null ? null : status.name());
        String filter = (campaignId == null ? "" : " and campaign_id=:campaignId")
                + (status == null ? "" : " and status=:status");
        return jdbc.query(SUBMISSION + "where id>:afterId" + filter + " order by id limit :limit", params, READ_SUBMISSION);
    }

    @Override
    public void lockProduct(CampaignSubmission submission) {
        // 相同商城、店铺和商品的审批跨活动串行，避免同时获得重叠的报名资格。
        jdbc.update("""
                insert into ops_campaign_product_lock(mall_id,merchant_id,goods_id) values (:mallId,:merchantId,:goodsId)
                on duplicate key update goods_id=values(goods_id)
                """, Map.of("mallId", submission.mallId(), "merchantId", submission.merchantId(), "goodsId", submission.goodsId()));
    }

    @Override
    public boolean hasCompetingApproval(Campaign campaign, CampaignSubmission submission) {
        var params = new MapSqlParameterSource("id", submission.id())
                .addValue("mallId", submission.mallId()).addValue("merchantId", submission.merchantId())
                .addValue("goodsId", submission.goodsId()).addValue("startTime", Timestamp.from(campaign.draft().startTime()))
                .addValue("endTime", Timestamp.from(campaign.draft().endTime()));
        return !jdbc.queryForList("""
                select s.id from ops_campaign_submission s join ops_campaign c on c.id=s.campaign_id
                where s.id<>:id and s.mall_id=:mallId and s.merchant_id=:merchantId and s.goods_id=:goodsId
                  and s.status in ('APPROVED','ACTIVE') and c.status='PUBLISHED'
                  and c.start_time<:endTime and c.end_time>:startTime limit 1
                """, params, Long.class).isEmpty();
    }

    @Override
    public long createSubmission(long campaignId, String mallId, String merchantId, String goodsId, BigDecimal price,
                                 String submitter) {
        var keys = new GeneratedKeyHolder();
        jdbc.update("""
                insert into ops_campaign_submission(campaign_id,mall_id,merchant_id,goods_id,member_price,submitter_id,status)
                values (:campaignId,:mallId,:merchantId,:goodsId,:price,:submitter,'PENDING')
                """, new MapSqlParameterSource(Map.of("campaignId", campaignId, "mallId", mallId,
                "merchantId", merchantId, "goodsId", goodsId, "price", price, "submitter", submitter)),
                keys, new String[]{"id"});
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    @Override
    public void resubmit(long id, BigDecimal price, String submitter) {
        jdbc.update("""
                update ops_campaign_submission set member_price=:price,submitter_id=:submitter,status='PENDING',reason=null
                where id=:id
                """, Map.of("id", id, "price", price, "submitter", submitter));
    }

    @Override
    public void updateSubmission(long id, CampaignSubmission.Status status, String reason, Long activityId, Instant retryAfter) {
        jdbc.update("""
                update ops_campaign_submission set status=:status,reason=:reason,activity_id=:activityId,retry_after=:retryAfter
                where id=:id
                """, new MapSqlParameterSource("id", id).addValue("status", status.name()).addValue("reason", reason)
                .addValue("activityId", activityId).addValue("retryAfter", retryAfter == null ? null : Timestamp.from(retryAfter)));
    }

    @Override
    public boolean hasPublishedProducts(long campaignId) {
        return !jdbc.queryForList("""
                select id from ops_campaign_submission where campaign_id=:campaignId
                and status in ('APPROVED','ACTIVE') limit 1
                """, Map.of("campaignId", campaignId), Long.class).isEmpty();
    }

    @Override
    public void expireCampaigns(Instant time) {
        jdbc.update("""
                update ops_campaign c set status = case when exists (
                    select 1 from ops_campaign_submission s where s.campaign_id=c.id and s.status in ('APPROVED','ACTIVE')
                ) then 'ENDING' else 'ENDED' end
                where c.status='PUBLISHED' and c.end_time<=:time
                """, Map.of("time", Timestamp.from(time)));
    }

    @Override
    public boolean retryDeferred(long id, Instant time) {
        return !jdbc.queryForList("""
                select id from ops_campaign_submission where id=:id and retry_after>:time
                """, Map.of("id", id, "time", Timestamp.from(time)), Long.class).isEmpty();
    }

    @Override
    public List<Long> due(Instant time, int limit) {
        return jdbc.queryForList("""
                select s.id from ops_campaign_submission s join ops_campaign c on c.id=s.campaign_id
                where (s.retry_after is null or s.retry_after<=:time)
                  and ((s.status='APPROVED' and (c.start_time<=:time or c.status in ('ENDING','ENDED')))
                    or (s.status='ACTIVE' and c.status in ('ENDING','ENDED'))
                    or (s.status='PENDING' and (c.status in ('ENDING','ENDED') or c.end_time<=:time)))
                order by case when c.status in ('ENDING','ENDED') and s.status in ('APPROVED','ACTIVE')
                              then 0 else 1 end, s.id limit :limit
                """, Map.of("time", Timestamp.from(time), "limit", limit), Long.class);
    }

    @Override
    public long count(CampaignSubmission.Status status) {
        return Objects.requireNonNull(jdbc.queryForObject("select count(*) from ops_campaign_submission where status=:status",
                Map.of("status", status.name()), Long.class));
    }

    private void replaceMalls(long id, List<String> malls) {
        jdbc.update("delete from ops_campaign_mall where campaign_id=:id", Map.of("id", id));
        jdbc.batchUpdate("insert into ops_campaign_mall(campaign_id,mall_id) values (:id,:mallId)",
                malls.stream().map(mallId -> new MapSqlParameterSource(Map.of("id", id, "mallId", mallId)))
                        .toArray(MapSqlParameterSource[]::new));
    }

    private List<Campaign> withMalls(List<Campaign> campaigns) {
        if (campaigns.isEmpty()) return campaigns;
        Map<Long, List<String>> malls = new HashMap<>();
        jdbc.query("select campaign_id,mall_id from ops_campaign_mall where campaign_id in (:ids) order by mall_id",
                Map.of("ids", campaigns.stream().map(Campaign::id).toList()), row -> {
                    malls.computeIfAbsent(row.getLong("campaign_id"), id -> new ArrayList<>()).add(row.getString("mall_id"));
                });
        return campaigns.stream().map(c -> {
            Campaign.Draft d = c.draft();
            return new Campaign(c.id(), new Campaign.Draft(d.name(), List.copyOf(malls.getOrDefault(c.id(), List.of())),
                    d.registrationStart(), d.registrationEnd(), d.startTime(), d.endTime(), d.targetCount(),
                    d.validMinutes(), d.rules()), c.status());
        }).toList();
    }

    private MapSqlParameterSource draftParams(Campaign.Draft d) {
        return new MapSqlParameterSource("name", d.name()).addValue("registrationStart", Timestamp.from(d.registrationStart()))
                .addValue("registrationEnd", Timestamp.from(d.registrationEnd())).addValue("startTime", Timestamp.from(d.startTime()))
                .addValue("endTime", Timestamp.from(d.endTime())).addValue("targetCount", d.targetCount())
                .addValue("validMinutes", d.validMinutes()).addValue("rules", d.rules());
    }
}
