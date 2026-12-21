package groupbuy.ops.domain.mall.integration.adapter.repository;

import java.util.Optional;

/** 商城商品服务连接配置，凭证由基础设施加密保存。 */
public interface MallSkuConfigurationRepository {
    /** 查询可展示的商城商品服务配置。 */
    Optional<View> findView(String mallId);

    /** 原子保存两个商城商品服务地址及对应凭证。 */
    void save(String mallId, String searchUrl, String verifyUrl, String credential);

    /** 开发者可展示的配置，凭证只返回存在标记。 */
    record View(String searchUrl, String verifyUrl, boolean credentialConfigured) {}
}
