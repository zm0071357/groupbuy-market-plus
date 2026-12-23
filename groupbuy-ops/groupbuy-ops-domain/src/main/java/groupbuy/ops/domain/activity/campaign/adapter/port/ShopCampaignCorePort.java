package groupbuy.ops.domain.activity.campaign.adapter.port;

import java.util.Optional;

import static groupbuy.ops.domain.activity.campaign.model.valobj.CampaignModels.Campaign;
import static groupbuy.ops.domain.activity.campaign.model.valobj.ShopCampaignEnrollmentModels.Enrollment;

/** 以大促专用幂等意图同步固定审核价及停止售卖。 */
public interface ShopCampaignCorePort {
    /** 查询首次激活调用是否已经提交。 */
    Optional<String> find(Enrollment enrollment);

    /** 按商城审核过的快照发布商品。 */
    String activate(Campaign campaign, Enrollment enrollment);

    /** 阻止新开团与参团，包含尚未开场的晚到发布意图。 */
    void stop(Enrollment enrollment);

    /** 关停时可明确标记为平台违规下架。 */
    void stop(Enrollment enrollment, boolean platformTakedown);
}
