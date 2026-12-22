package groupbuy.ops.domain.mall.integration.adapter.repository;

import groupbuy.ops.domain.mall.integration.model.valobj.MallCustomerEligibilityRuleVO;

import java.util.Optional;

/** 保存单个商城的老带新门槛。 */
public interface MallCustomerEligibilityRuleRepository {
    /** 读取商城自行配置的门槛。 */
    Optional<MallCustomerEligibilityRuleVO> find(String mallId);

    /** 原子保存商城的两个门槛。 */
    void save(String mallId, MallCustomerEligibilityRuleVO rule);
}
