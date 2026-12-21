package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.workbench.WorkbenchViews.*;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** 按平台、商城或单店读取工作台数据。 */
public interface OperationsWorkbenchDao {
    Inbox inbox();

    List<QueueItem> queue(@Param("status") String status, @Param("afterTime") Instant afterTime,
                          @Param("afterId") Long afterId, @Param("take") int take);

    List<DailyRow> daily(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                        @Param("group") String group, @Param("now") Instant now, @Param("from") Instant from,
                        @Param("to") Instant to, @Param("offset") int offset,
                        @Param("take") int take);

    DailyRow publishedDaily(@Param("mallId") String mallId, @Param("id") String id);

    List<Campaign> campaigns(@Param("mallId") String mallId, @Param("status") String status, @Param("now") Instant now,
                             @Param("offset") int offset, @Param("take") int take);

    int campaignExists(@Param("mallId") String mallId, @Param("campaignId") long campaignId);

    List<Submission> submissions(@Param("mallId") String mallId, @Param("campaignId") long campaignId,
                                 @Param("merchantId") String merchantId, @Param("status") String status,
                                 @Param("offset") int offset, @Param("take") int take);

    List<Shop> shops(@Param("mallId") String mallId, @Param("offset") int offset, @Param("take") int take);

    List<Shop> shopsByIds(@Param("mallId") String mallId, @Param("merchantIds") List<String> merchantIds);

    List<ShopName> shopNames(@Param("mallId") String mallId, @Param("merchantIds") List<String> merchantIds);

    void saveShopName(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                      @Param("shopName") String shopName);

    /** 持久化记录保留完整活动配置的 JSON。 */
    record DailyRow(String id, String merchantId, String shopName, long version, String status, String goodsName,
                    BigDecimal originalPrice, String specJson, String activityId, String reason) {}

    record ShopName(String merchantId, String shopName) {}
}
