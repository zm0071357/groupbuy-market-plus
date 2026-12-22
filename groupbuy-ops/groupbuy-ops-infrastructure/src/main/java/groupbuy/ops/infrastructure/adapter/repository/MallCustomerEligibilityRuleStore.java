package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerEligibilityRuleRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.MallCustomerEligibilityRuleVO;
import groupbuy.ops.infrastructure.dao.MallCustomerEligibilityRuleDao;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** 运营服务中的商城老带新门槛仓储，与拼团核心共用配置表。 */
@Repository
public class MallCustomerEligibilityRuleStore implements MallCustomerEligibilityRuleRepository {
    private final MallCustomerEligibilityRuleDao dao;

    public MallCustomerEligibilityRuleStore(MallCustomerEligibilityRuleDao dao) {
        this.dao = dao;
    }

    @Override
    public Optional<MallCustomerEligibilityRuleVO> find(String mallId) {
        return Optional.ofNullable(dao.find(mallId))
                .map(row -> new MallCustomerEligibilityRuleVO(row.newCustomerDays(), row.maxCompletedOrders()));
    }

    @Override
    public void save(String mallId, MallCustomerEligibilityRuleVO rule) {
        dao.save(mallId, rule.newCustomerDays(), rule.maxCompletedOrders());
    }
}
