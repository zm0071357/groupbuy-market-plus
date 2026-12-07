package groupbuy.ops.domain.campaign;

import java.time.Instant;
import java.util.List;

/** 大促与报名在同一事务内完成必要的状态检查和写入。 */
public interface CampaignRepository {
    Campaign find(long id, boolean lock);
    List<Campaign> list(long afterId, int limit, String mallId, Instant time);
    long create(Campaign.Draft draft);
    void update(long id, Campaign.Draft draft);
    void updateStatus(long id, Campaign.Status status);
    void expireCampaigns(Instant time);
}
