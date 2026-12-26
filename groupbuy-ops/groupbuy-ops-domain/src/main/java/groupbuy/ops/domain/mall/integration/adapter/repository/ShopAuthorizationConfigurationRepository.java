package groupbuy.ops.domain.mall.integration.adapter.repository;

import java.util.Optional;

/** 商城授权核验地址和服务凭证的配置契约。 */
public interface ShopAuthorizationConfigurationRepository {
    /** 仅校验本地目标策略，供标准配置预览和提交时复核。 */
    boolean allowsAddress(String mallId, String url);

    /** 查询开发者页面可见的配置。 */
    Optional<View> findView(String mallId);

    /** 保存授权核验地址及对应的新服务凭证。 */
    void save(String mallId, String verificationUrl, String credential, boolean bearerEnabled, boolean retainCredential);

    /** 可展示的核验配置。 */
    record View(String verificationUrl, boolean credentialConfigured, boolean bearerEnabled) {}
}
