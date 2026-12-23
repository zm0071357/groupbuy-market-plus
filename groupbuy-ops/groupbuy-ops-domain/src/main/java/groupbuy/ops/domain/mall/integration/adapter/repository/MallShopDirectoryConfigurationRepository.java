package groupbuy.ops.domain.mall.integration.adapter.repository;

import java.util.Optional;

/** 管理商城运营批量店铺资料的调用配置。 */
public interface MallShopDirectoryConfigurationRepository {
    /** 读取可展示的地址及凭证存在状态。 */
    Optional<View> findView(String mallId);

    /** 保存商城目录地址和新的调用凭证。 */
    void save(String mallId, String directoryUrl, String credential, boolean bearerEnabled, boolean retainCredential);

    /** 公开的商城目录配置，只显示凭证存在状态。 */
    record View(String directoryUrl, boolean credentialConfigured, boolean bearerEnabled) {}
}
