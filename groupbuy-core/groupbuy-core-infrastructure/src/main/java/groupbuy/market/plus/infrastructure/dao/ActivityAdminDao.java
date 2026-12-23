package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.CampaignProduct;
import groupbuy.market.plus.infrastructure.dao.po.ManagedActivity;
import groupbuy.market.plus.infrastructure.dao.po.SCSkuActivity;
import groupbuy.market.plus.infrastructure.dao.po.Sku;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 后台草稿和商品发布持久化接口。 */
@Mapper
public interface ActivityAdminDao {
    /** 查询一页可供配置的商品。 */
    List<Sku> products(@Param("owner") ActivityOwnerVO owner, @Param("afterId") long afterId, @Param("limit") int limit);

    /** 查询目标商品，发布时锁定该商品以串行处理其活动映射。 */
    Sku product(@Param("owner") ActivityOwnerVO owner, @Param("goodsId") String goodsId, @Param("source") String source,
                @Param("channel") String channel, @Param("lock") boolean lock);

    /** 查询一页后台活动。 */
    List<ManagedActivity> list(@Param("owner") ActivityOwnerVO owner, @Param("afterId") long afterId, @Param("limit") int limit);

    /** 查找草稿，变更状态时锁行。 */
    ManagedActivity find(@Param("owner") ActivityOwnerVO owner, @Param("id") long id, @Param("lock") boolean lock);

    /** 创建草稿并回填主键。 */
    int create(@Param("owner") ActivityOwnerVO owner, @Param("activity") ManagedActivity activity);

    /** 更新草稿，发布后拒绝修改。 */
    int updateDraft(@Param("owner") ActivityOwnerVO owner, @Param("activity") ManagedActivity activity);

    /** 更新已锁定的管理记录状态。 */
    int changeState(@Param("owner") ActivityOwnerVO owner, @Param("activity") ManagedActivity activity);

    /** 仅释放无在途组队且已下架、结束或失效的原商品映射。 */
    int replaceInactiveMapping(@Param("owner") ActivityOwnerVO owner, @Param("mapping") SCSkuActivity mapping);

    /** 为尚无活动的商品创建映射。 */
    int insertMapping(@Param("owner") ActivityOwnerVO owner, @Param("mapping") SCSkuActivity mapping);

    /** 查询已锁商品的活动映射。 */
    Long findMappedActivity(@Param("owner") ActivityOwnerVO owner, @Param("mapping") SCSkuActivity mapping);

    /** 在可信活动发布时为商家商品建立内部映射。 */
    int insertScopedProduct(@Param("owner") ActivityOwnerVO owner, @Param("sku") Sku sku);

    /** 按商家归属更新商品缓存。 */
    int updateScopedProduct(@Param("owner") ActivityOwnerVO owner, @Param("sku") Sku sku);

    /** 校验商城已启用，发布事务读取时同时锁定商城状态。 */
    Boolean campaignMallEnabled(@Param("mallId") String mallId, @Param("lock") boolean lock);

    /** 为尚未配置的商城补一条默认策略，与 OPS 玩法调整使用同一行锁。 */
    void ensureGameplayPolicy(@Param("mallId") String mallId);

    /** 读取并锁定商城经营配置。 */
    Integer lockMallActivityPlayMask(@Param("mallId") String mallId);

    /** 检查同归属商品已有可售活动的时段冲突。 */
    boolean hasCampaignConflict(@Param("owner") ActivityOwnerVO owner, @Param("goodsId") String goodsId,
                                @Param("source") String source, @Param("channel") String channel,
                                @Param("startTime") Instant startTime, @Param("endTime") Instant endTime);

    /** 确保报名存在，以主键串行处理重复发布与下架。 */
    void reserveCampaignProduct(@Param("submissionId") long submissionId);

    /** 在发布或下架事务中读取已锁定的报名结果。 */
    CampaignProduct findCampaignProductForUpdate(@Param("submissionId") long submissionId);

    /** 把首次发布的活动编号和归属写回报名。 */
    int recordCampaignOfferPublication(@Param("submissionId") long submissionId, @Param("owner") ActivityOwnerVO owner,
                                       @Param("activityId") long activityId,
                                       @Param("campaignRequest") String campaignRequest);

    int recordCampaignPublication(@Param("submissionId") long submissionId, @Param("owner") ActivityOwnerVO owner,
                                  @Param("activityId") long activityId);

    /** 判断活动是否由大促报名创建。 */
    boolean isCampaignActivity(@Param("activityId") long activityId);

    /** 判断活动是否由店铺日常拼团工作区创建。 */
    boolean isShopDailyActivity(@Param("activityId") long activityId);

    /** 标记报名已关闭，阻止后续发布。 */
    int cancelCampaignProduct(@Param("submissionId") long submissionId);

    /** 关闭指定归属的活动开团。 */
    int stopManagedOpening(@Param("owner") ActivityOwnerVO owner, @Param("activityId") long activityId);
}
