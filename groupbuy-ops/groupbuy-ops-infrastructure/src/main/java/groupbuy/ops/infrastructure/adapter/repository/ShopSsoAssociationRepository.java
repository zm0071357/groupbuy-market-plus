package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.shopsso.ShopAssociationRepository;
import groupbuy.ops.domain.shopsso.ShopSsoException;
import groupbuy.ops.infrastructure.dao.ShopSsoAssociationDao;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/** 通过数据库唯一约束保证一个商城店铺只建立一次团一团关联。 */
@Repository
public class ShopSsoAssociationRepository implements ShopAssociationRepository {
    @Resource
    private ShopSsoAssociationDao associations;

    @Override
    public Optional<String> findMerchantId(String mallId, String externalShopId) {
        return Optional.ofNullable(associations.findMerchantId(mallId, externalShopId));
    }

    @Override
    public String findOrCreate(String mallId, String externalShopId) {
        associations.insertIfAbsent(mallId, externalShopId, UUID.randomUUID().toString());
        String merchantId = associations.findMerchantIdForUpdate(mallId, externalShopId);
        if (merchantId == null) {
            throw ShopSsoException.workspaceUnavailable();
        }
        return merchantId;
    }
}
