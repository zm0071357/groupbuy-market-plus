package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkipGroupThresholdRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.MallSkipGroupThresholdVO;
import groupbuy.ops.infrastructure.dao.MallSkipGroupThresholdDao;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 将商城免拼设置保存到共用数据库。 */
@Repository
public class MallSkipGroupThresholdStore implements MallSkipGroupThresholdRepository {
    private final MallSkipGroupThresholdDao dao;

    public MallSkipGroupThresholdStore(MallSkipGroupThresholdDao dao) {
        this.dao = dao;
    }

    @Override
    public Optional<MallSkipGroupThresholdVO> find(String mallId) {
        return Optional.ofNullable(dao.find(mallId)).map(row -> new MallSkipGroupThresholdVO(row.enabled(), row.requiredOrders()));
    }

    @Override
    public void save(String mallId, MallSkipGroupThresholdVO threshold) {
        dao.save(mallId, threshold.enabled(), threshold.requiredOrders());
    }
}
