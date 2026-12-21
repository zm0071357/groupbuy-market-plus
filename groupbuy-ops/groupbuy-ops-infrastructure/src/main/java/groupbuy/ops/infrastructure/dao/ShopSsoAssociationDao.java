package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 读写商铺首次接入关联。 */
public interface ShopSsoAssociationDao {
    String findMerchantId(@Param("mallId") String mallId, @Param("externalShopId") String externalShopId);

    int insertIfAbsent(@Param("mallId") String mallId, @Param("externalShopId") String externalShopId,
                       @Param("merchantId") String merchantId);

    String findMerchantIdForUpdate(@Param("mallId") String mallId, @Param("externalShopId") String externalShopId);
}
