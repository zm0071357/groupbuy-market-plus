package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.management.adapter.repository.MallActivityPolicyRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;
import groupbuy.ops.infrastructure.dao.MallActivityPolicyDao;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 通过共用数据库保存本商城的活动规则。 */
@Repository
public class MallActivityPolicyStore implements MallActivityPolicyRepository {
    private final MallActivityPolicyDao dao;

    public MallActivityPolicyStore(MallActivityPolicyDao dao) {
        this.dao = dao;
    }

    @Override
    public Optional<MallActivityPolicy> find(String mallId) {
        return Optional.ofNullable(dao.find(mallId))
                .map(row -> new MallActivityPolicy(row.playMask(), row.discountMask()));
    }

    @Override
    public void save(String mallId, MallActivityPolicy policy) {
        dao.save(mallId, policy.playMask(), policy.discountMask());
    }
}
