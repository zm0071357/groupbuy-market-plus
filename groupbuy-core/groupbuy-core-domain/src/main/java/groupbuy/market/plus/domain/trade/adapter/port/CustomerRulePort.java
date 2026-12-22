package groupbuy.market.plus.domain.trade.adapter.port;

import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;

import java.util.Optional;

/** 读取认证商城当前用于新开老带新组队的门槛。 */
public interface CustomerRulePort {
    /** 商城未配置时返回空。 */
    Optional<CustomerRuleVO> findByMallId(String mallId);
}
