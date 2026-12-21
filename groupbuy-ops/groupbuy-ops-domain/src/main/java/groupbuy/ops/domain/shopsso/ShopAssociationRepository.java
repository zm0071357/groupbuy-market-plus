package groupbuy.ops.domain.shopsso;

import java.util.Optional;

/** 持久化商城店铺编号和团一团店铺编号的首次接入关系。 */
public interface ShopAssociationRepository {
    Optional<String> findMerchantId(String mallId, String externalShopId);

    /** 同一商城和店铺并发注册时返回同一号码，并保留原首次接入时间。 */
    String findOrCreate(String mallId, String externalShopId);
}
