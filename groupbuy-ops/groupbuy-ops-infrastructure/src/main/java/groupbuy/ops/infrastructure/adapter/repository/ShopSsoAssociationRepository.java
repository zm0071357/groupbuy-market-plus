package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.shop.access.adapter.repository.ShopAssociationRepository;
import groupbuy.ops.infrastructure.dao.ShopSsoAssociationDao;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;

/** 通过数据库唯一约束保证一个商城店铺只建立一次团一团关联。 */
@Repository
public class ShopSsoAssociationRepository implements ShopAssociationRepository {
    @Resource
    private ShopSsoAssociationDao associations;

    @Override
    public boolean exists(String mallId, String externalShopId) {
        return associations.exists(mallId, externalShopId);
    }

    @Override
    public void registerIfAbsent(String mallId, String externalShopId) {
        associations.insertIfAbsent(mallId, externalShopId);
    }
}
