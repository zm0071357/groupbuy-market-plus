package groupbuy.ops.domain.activity.campaign.adapter.repository;

import groupbuy.ops.domain.activity.campaign.adapter.port.CampaignSkuReservationPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.CampaignCard;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Enrollment;

/** 按商城和当前店铺隔离新版大促报名。业务锁由现有店铺关联行提供。 */
public interface ShopCampaignEnrollmentRepository extends CampaignSkuReservationPort {
    /** 读取归属范围内的 SKU 报名。 */
    Optional<Enrollment> findSku(String mallId, String merchantId, long campaignId, String skuId);

    /** 读取报名详情。商家必须指定店铺，商城审核可以查看该商城全部。 */
    Optional<Enrollment> find(String mallId, String merchantId, long campaignId, long id);

    /** 锁定处置范围内的报名，读取调度最新提交的状态。 */
    Optional<Enrollment> findForUpdate(String mallId, String merchantId, long campaignId, long id);

    /** 按已审核和待审核选取商城及店铺报名。 */
    List<Enrollment> list(String mallId, String merchantId, Long campaignId, String reviewType, int offset, int take);

    /** 按报名截止时间分页读取可报名或已发布的大促。 */
    List<CampaignCard> campaigns(String mallId, String merchantId, boolean available, Instant now, int offset, int take);

    /** 读取店铺针对该大促已经提交的 SKU 数量。 */
    long countForCampaign(String mallId, String merchantId, long campaignId);

    /** 审核时忽略同一条报名已有的预留。 */
    boolean hasOtherReservation(Enrollment row);

    /** 新建一个 SKU 的报名。 */
    void insert(Enrollment enrollment);

    /** 只有原版本相同才允许写入。 */
    boolean replace(Enrollment previous, Enrollment revised);

    /** 取需要开场、复核、审核超时或结束补偿的记录。 */
    List<Enrollment> due(Instant now, int limit);
}
