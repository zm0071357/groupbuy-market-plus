package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.ICampaignDao.CampaignRow;
import groupbuy.ops.infrastructure.dao.po.ShopCampaignEnrollmentPO;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 新版商城大促报价与排期查询。 */
public interface ShopCampaignEnrollmentDao {
    ShopCampaignEnrollmentPO findSku(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                     @Param("campaignId") long campaignId, @Param("skuId") String skuId);

    ShopCampaignEnrollmentPO find(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                  @Param("campaignId") long campaignId, @Param("id") long id);

    ShopCampaignEnrollmentPO findForUpdate(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                           @Param("campaignId") long campaignId, @Param("id") long id);

    List<ShopCampaignEnrollmentPO> list(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                       @Param("campaignId") Long campaignId, @Param("reviewType") String reviewType,
                                       @Param("offset") int offset, @Param("take") int take);

    List<CampaignRow> campaigns(@Param("mallId") String mallId, @Param("available") boolean available,
                                 @Param("now") Instant now, @Param("offset") int offset, @Param("take") int take);

    List<CampaignCount> counts(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                @Param("campaignIds") List<Long> campaignIds);

    int insert(ShopCampaignEnrollmentPO row);

    int replace(@Param("expected") long expected, @Param("row") ShopCampaignEnrollmentPO row);

    List<ShopCampaignEnrollmentPO> due(@Param("now") Instant now, @Param("limit") int limit);

    boolean hasReservation(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                           @Param("skuId") String skuId, @Param("start") Instant start, @Param("end") Instant end,
                           @Param("excludedId") Long excludedId);

    record CampaignCount(long campaignId, long submittedSkus) {}
}
