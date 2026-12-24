package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.Key;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.Takedown;
import groupbuy.ops.domain.activity.enforcement.model.valobj.ActivityEnforcementModels.Type;
import groupbuy.ops.infrastructure.dao.po.ActivityEnforcementPO;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 监管目标读取、下架任务领取和确认。 */
public interface ActivityEnforcementDao {
    List<ActivityEnforcementPO> list(@Param("scope") OpsPlatformEnum scope, @Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                    @Param("type") Type type, @Param("keyword") String keyword,
                                    @Param("now") Instant now, @Param("key") Key key,
                                    @Param("offset") int offset, @Param("limit") int limit);

    boolean mallBelongsToPlatform(@Param("scope") OpsPlatformEnum scope, @Param("mallId") String mallId);

    ActivityEnforcementPO find(@Param("key") Key key);

    Long lockDirectActivity(@Param("key") Key key, @Param("now") Instant now);

    boolean isCampaignSkuTakenDown(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                   @Param("campaignId") long campaignId, @Param("skuId") String skuId);

    int register(Takedown row);

    List<ActivityEnforcementPO> due(@Param("now") Instant now, @Param("limit") int limit);

    int claim(@Param("key") Key key, @Param("now") Instant now, @Param("lease") Instant lease);

    int retry(@Param("key") Key key, @Param("lease") Instant lease, @Param("retryAt") Instant retryAt);

    int complete(@Param("key") Key key, @Param("at") Instant at);
}
