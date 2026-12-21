package groupbuy.ops.domain.workbench;

import groupbuy.ops.domain.workbench.WorkbenchViews.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Map;

/** 查询 OPS 已有的入驻申请、商城大促、日常活动与店铺关联。 */
public interface OperationsWorkbenchRepository {
    Inbox inbox();

    List<QueueItem> queue(String status, Instant afterTime, Long afterId, int take);

    List<Daily> daily(String mallId, String merchantId, String group, Instant now, Instant from, Instant to, int offset, int take);

    Optional<Daily> publishedDaily(String mallId, String id);

    List<Campaign> campaigns(String mallId, String status, Instant now, int offset, int take);

    boolean campaignExists(String mallId, long campaignId);

    List<Submission> submissions(String mallId, long campaignId, String merchantId, String status, int offset, int take);

    List<Shop> shops(String mallId, int offset, int take);

    List<Shop> shopsByIds(String mallId, List<String> merchantIds);

    Map<String, String> shopNames(String mallId, List<String> merchantIds);

    void saveShopName(String mallId, String merchantId, String shopName);
}
