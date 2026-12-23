package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallBearerPolicyRepository;
import groupbuy.ops.infrastructure.dao.MallBearerPolicyDao;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Repository;

import java.util.List;

/** 读取商城全局开关和各接口的凭证配置状态。 */
@Repository
@MerchantFeatureComponent
public class MallBearerPolicyStore implements MallBearerPolicyRepository {
    private final MallBearerPolicyDao dao;

    public MallBearerPolicyStore(MallBearerPolicyDao dao) {
        this.dao = dao;
    }

    @Override
    public boolean isGlobalEnabled(String mallId) {
        return Boolean.TRUE.equals(dao.findGlobalEnabled(mallId));
    }

    @Override
    public List<String> findConfiguredEndpointsWithoutCredential(String mallId) {
        return dao.findConfiguredEndpointsWithoutCredential(mallId);
    }

    @Override
    public void saveGlobalEnabled(String mallId, boolean enabled) {
        dao.saveGlobalEnabled(mallId, enabled);
    }
}
