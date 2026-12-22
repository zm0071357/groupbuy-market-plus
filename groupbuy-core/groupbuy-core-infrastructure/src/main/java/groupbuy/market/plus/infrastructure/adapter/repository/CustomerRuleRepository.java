package groupbuy.market.plus.infrastructure.adapter.repository;

import groupbuy.market.plus.domain.trade.adapter.port.CustomerRulePort;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.infrastructure.dao.CustomerRuleDao;
import org.springframework.stereotype.Repository;

import javax.annotation.Resource;
import java.util.Optional;

/** 读取运营平台保存的商城老带新门槛。 */
@Repository
public class CustomerRuleRepository implements CustomerRulePort {
    @Resource
    private CustomerRuleDao customerRuleDao;

    @Override
    public Optional<CustomerRuleVO> findByMallId(String mallId) {
        return Optional.ofNullable(customerRuleDao.find(mallId));
    }
}
