package groupbuy.ops.domain.mall.integration.adapter.repository;

import java.util.List;

/** 保存商城全局 Bearer 设置，并检查已登记的服务凭证。 */
public interface MallBearerPolicyRepository {
    /** 查询全局开关，尚未设置时返回关闭。 */
    boolean isGlobalEnabled(String mallId);

    /** 返回已登记地址但缺少凭证的接口名称。 */
    List<String> findConfiguredEndpointsWithoutCredential(String mallId);

    /** 保存商城全局开关。 */
    void saveGlobalEnabled(String mallId, boolean enabled);
}
