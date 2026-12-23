package groupbuy.market.plus.domain.activity.adapter.repository;

import groupbuy.market.plus.domain.activity.model.entity.ManagedActivityEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.CampaignProductOfferVO;

import java.math.BigDecimal;
import java.util.List;

/** 运营活动的查询与原子状态变更。 */
public interface ActivityAdminRepository {

    /** 后台可选择的商品及其来源渠道。 */
    record Product(Long id, String goodsId, String name, String source, String channel, BigDecimal originalPrice,
                   Boolean enabled) {
        public Product(Long id, String goodsId, String name, String source, String channel, BigDecimal originalPrice) {
            this(id, goodsId, name, source, channel, originalPrice, true);
        }
    }

    /** 按商品主键正序查询商品。 */
    List<Product> products(ActivityOwnerVO owner, long afterId, int limit);

    /** 获取指定来源渠道的商品。 */
    Product product(ActivityOwnerVO owner, ActivityDraftVO draft);

    /** 同步商家商品，保留同一商品标识原有的中台映射。 */
    void syncProduct(ActivityOwnerVO owner, String goodsId, String name, BigDecimal originalPrice);

    /** 同步商品及上架状态，省略状态时保留原状态。 */
    void syncProduct(ActivityOwnerVO owner, String goodsId, String name, BigDecimal originalPrice, Boolean enabled);

    /** 按草稿主键正序查询管理记录。 */
    List<ManagedActivityEntity> list(ActivityOwnerVO owner, long afterId, int limit);

    /** 获取一条管理记录。 */
    ManagedActivityEntity find(ActivityOwnerVO owner, long id);

    /** 新建可编辑的活动草稿。 */
    long create(ActivityOwnerVO owner, ActivityDraftVO draft);

    /** 更新尚未发布的草稿。 */
    boolean update(ActivityOwnerVO owner, long id, ActivityDraftVO draft);

    /** 发布当前草稿，若被修改或商品占用则拒绝。 */
    long publish(ActivityOwnerVO owner, long id, ActivityDraftVO expectedDraft);

    /** 判断大促报名归属的商城是否处于启用状态。 */
    boolean campaignMallEnabled(ActivityOwnerVO owner);

    /** 检查当前商品映射是否与报名时间重叠，或是否仍有在途拼团。 */
    boolean hasCampaignConflict(ActivityOwnerVO owner, ActivityDraftVO draft);

    /** 将一条报名幂等地转成已发布的活动。 */
    long publishCampaignProduct(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft);

    /** 在商品行锁内试算并发布已审核玩法。 */
    long publishCampaignOffer(long submissionId, ActivityOwnerVO owner, ActivityDraftVO draft,
                              CampaignProductOfferVO offer);

    /** 停止对应活动的新开团，尚未发布时记录取消。 */
    void offlineCampaignProduct(long submissionId);

    /** 违规下架时禁止关联的在途团虚拟成团。 */
    void offlineCampaignProduct(long submissionId, boolean platformTakedown);

    /** 停止新开团，保留已有组队所用的活动记录。 */
    boolean offline(ActivityOwnerVO owner, long id);

    /** 违规关停活动并禁止在途团虚拟成团。 */
    boolean offline(ActivityOwnerVO owner, long id, boolean platformTakedown);
}
