package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 商城全局 Bearer 开关及接口凭证状态的数据库映射。 */
public interface MallBearerPolicyDao {
    /** 查询商城是否属于当前已授权的内部管理范围。 */
    boolean internalMallInScope(@Param("mallId") String mallId, @Param("ownerAccountId") Long ownerAccountId);

    /** 保持已有全局开关值，建立并锁定用于串行化写入的运营配置行。 */
    void lockOrInitializeGlobalPolicy(@Param("mallId") String mallId);

    /** 读取商城全局开关，无记录时返回 null。 */
    Boolean findGlobalEnabled(@Param("mallId") String mallId);

    /** 检查该商城已登记且缺少凭证的接口。 */
    List<String> findConfiguredEndpointsWithoutCredential(@Param("mallId") String mallId);

    /** 新增或更新商城全局开关。 */
    void saveGlobalEnabled(@Param("mallId") String mallId, @Param("enabled") boolean enabled);
}
