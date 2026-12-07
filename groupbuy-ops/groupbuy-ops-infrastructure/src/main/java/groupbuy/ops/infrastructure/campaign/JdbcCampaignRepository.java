package groupbuy.ops.infrastructure.campaign;

import groupbuy.ops.domain.campaign.Campaign;
import groupbuy.ops.domain.campaign.CampaignRepository;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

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
    private static final RowMapper<Campaign> READ_CAMPAIGN = (row, n) -> new Campaign(row.getLong("id"),
            new Campaign.Draft(row.getString("name"), List.of(), row.getTimestamp("registration_start").toInstant(),
                    row.getTimestamp("registration_end").toInstant(), row.getTimestamp("start_time").toInstant(),
                    row.getTimestamp("end_time").toInstant(), row.getInt("target_count"), row.getInt("valid_minutes"),
                    row.getString("rules")), Campaign.Status.valueOf(row.getString("status")));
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
    public void expireCampaigns(Instant time) {
        jdbc.update("""
                update ops_campaign set status='ENDED' where status='PUBLISHED' and end_time<=:time
                """, Map.of("time", Timestamp.from(time)));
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
