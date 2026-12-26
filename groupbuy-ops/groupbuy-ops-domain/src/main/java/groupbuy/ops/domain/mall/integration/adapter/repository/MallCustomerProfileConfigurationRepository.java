package groupbuy.ops.domain.mall.integration.adapter.repository;

import java.util.Optional;

/** 管理每家商城的老带新用户资格查询配置。 */
public interface MallCustomerProfileConfigurationRepository {
    /** 仅校验本地目标策略，供标准配置预览和提交时复核。 */
    boolean allowsAddress(String mallId, String url);

    /** 读取可展示的地址及凭证存在状态。 */
    Optional<View> findView(String mallId);

    /** 保存商城查询地址和新的调用凭证。 */
    void save(String mallId, String profileUrl, String credential, boolean bearerEnabled, boolean retainCredential);

    /** 公开的商城用户资格查询配置，只显示凭证存在状态。 */
    record View(String profileUrl, boolean credentialConfigured, boolean bearerEnabled) {}
}
