package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.InternalMallServiceConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallBearerPolicyRepository;
import groupbuy.ops.infrastructure.dao.MallBearerPolicyDao;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Supplier;

/** 读取商城全局开关和各接口的凭证配置状态。 */
@Repository
public class MallBearerPolicyStore implements MallBearerPolicyRepository, InternalMallServiceConfigurationRepository {
    private final MallBearerPolicyDao dao;

    public MallBearerPolicyStore(MallBearerPolicyDao dao) {
        this.dao = dao;
    }

    @Override
    public void requireInScope(String mallId, Long ownerAccountId) {
        if (!dao.internalMallInScope(mallId, ownerAccountId)) {
            throw new OpsException(OpsErrorCodeEnum.NOT_FOUND);
        }
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public <T> T withLockedConfiguration(String mallId, Long ownerAccountId, Supplier<T> operation) {
        requireInScope(mallId, ownerAccountId);
        // 先建立并锁定运营配置行，避免为运营数据库账号增加核心表写入权限。
        dao.lockOrInitializeGlobalPolicy(mallId);
        return operation.get();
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
