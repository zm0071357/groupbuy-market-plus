package groupbuy.ops.domain.shop.access.adapter.repository;

/** 记录商城店铺首次进入团一团工作区的关联。 */
public interface ShopAssociationRepository {
    /** 判断该商城的指定店铺是否已建立关联。 */
    boolean exists(String mallId, String externalShopId);

    /** 记录首次接入，重复或并发接入时保留原记录。 */
    void registerIfAbsent(String mallId, String externalShopId);
}
