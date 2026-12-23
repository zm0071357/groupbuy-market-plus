package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.infrastructure.dao.po.CustomerProfileConfiguration;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 从核心和 OPS 的共享库按已认证商城查询资格接口配置。 */
@Mapper
public interface CustomerProfileConfigurationDao {
    /** 同时读取商城的查询地址、对应凭证与实际 Bearer 开关。 */
    CustomerProfileConfiguration find(@Param("mallId") String mallId);
}
