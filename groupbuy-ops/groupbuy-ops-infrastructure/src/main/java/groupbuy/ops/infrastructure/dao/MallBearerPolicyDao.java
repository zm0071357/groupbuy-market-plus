package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 商城全局 Bearer 开关及接口凭证状态的数据库映射。 */
public interface MallBearerPolicyDao {
    /** 读取商城全局开关，无记录时返回 null。 */
    Boolean findGlobalEnabled(@Param("mallId") String mallId);

    /** 检查该商城已登记且缺少凭证的接口。 */
    List<String> findConfiguredEndpointsWithoutCredential(@Param("mallId") String mallId);

    /** 新增或更新商城全局开关。 */
    void saveGlobalEnabled(@Param("mallId") String mallId, @Param("enabled") boolean enabled);
}
