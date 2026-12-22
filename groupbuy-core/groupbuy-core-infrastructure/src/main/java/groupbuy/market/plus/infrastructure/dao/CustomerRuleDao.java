package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 按认证商城读取当前门槛，两项同时读取以保证来自同一版本。 */
@Mapper
public interface CustomerRuleDao {
    /** 查询一份商城规则，未配置时返回空。 */
    CustomerRuleVO find(@Param("mallId") String mallId);
}
