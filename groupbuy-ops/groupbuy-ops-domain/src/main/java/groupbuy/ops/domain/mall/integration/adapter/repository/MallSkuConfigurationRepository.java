package groupbuy.ops.domain.mall.integration.adapter.repository;

import java.util.Optional;

/** 商城商品搜索和复核服务的配置，凭证由基础设施加密保存。 */
public interface MallSkuConfigurationRepository {
    /** 仅校验本地目标策略，供标准配置预览和提交时复核。 */
    boolean allowsAddress(String mallId, String url);

    /** 查询可展示的商城商品服务配置和历史共用凭证状态。 */
    Optional<View> findView(String mallId);

    /** 原子保存提交的商品服务配置。对应参数为空时沿用该端点全部原有配置。 */
    void save(String mallId, EndpointChange search, EndpointChange verify, boolean legacySharedMode);

    /** 保存单个端点时的地址、独立开关和凭证变更。 */
    record EndpointChange(String url, boolean bearerEnabled, String credential, boolean retainCredential) {
        @Override
        public String toString() {
            return "SkuEndpointChange[credential=protected]";
        }
    }

    /** 凭证只返回存在标记，历史共用状态仅用于保护新版独立配置。 */
    record View(String searchUrl, String verifyUrl, boolean searchCredentialConfigured, boolean verifyCredentialConfigured,
                boolean searchBearerEnabled, boolean verifyBearerEnabled, boolean legacySharedCredential) {}
}
