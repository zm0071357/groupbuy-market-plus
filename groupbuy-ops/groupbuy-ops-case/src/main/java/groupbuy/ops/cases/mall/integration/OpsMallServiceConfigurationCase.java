package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.account.ops.model.valobj.RoleCodeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.mall.integration.adapter.repository.InternalMallServiceConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerProfileConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallShopDirectoryConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.ShopAuthorizationConfigurationRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallManagementPermissionEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/** 内部账号按所属商城复用接入接口和凭证的配置规则。 */
@Service
public class OpsMallServiceConfigurationCase {
    private final InternalMallServiceConfigurationRepository access;
    private final ShopAuthorizationConfigurationCase shopAuthorization;
    private final MallShopDirectoryConfigurationCase shopDirectory;
    private final MallSkuConfigurationCase sku;
    private final MallCustomerProfileConfigurationCase customerProfile;
    private final MallBearerPolicyCase bearerPolicy;

    public OpsMallServiceConfigurationCase(InternalMallServiceConfigurationRepository access,
                                           ShopAuthorizationConfigurationCase shopAuthorization,
                                           MallShopDirectoryConfigurationCase shopDirectory,
                                           MallSkuConfigurationCase sku,
                                           MallCustomerProfileConfigurationCase customerProfile,
                                           MallBearerPolicyCase bearerPolicy) {
        this.access = access;
        this.shopAuthorization = shopAuthorization;
        this.shopDirectory = shopDirectory;
        this.sku = sku;
        this.customerProfile = customerProfile;
        this.bearerPolicy = bearerPolicy;
    }

    /** 返回店铺授权核验地址和凭证配置状态。 */
    public ShopAuthorizationConfigurationRepository.View getShopAuthorization(SessionIdentityVO actor, String mallId) {
        return read(actor, mallId, () -> shopAuthorization.get(mallId));
    }

    /** 保存本商城的店铺授权核验配置。 */
    public ShopAuthorizationConfigurationRepository.View saveShopAuthorization(SessionIdentityVO actor, String mallId,
                                                                                 String url, String credential, Boolean bearerEnabled) {
        return write(actor, mallId, () -> shopAuthorization.save(mallId, url, credential, bearerEnabled));
    }

    /** 返回店铺资料地址和凭证配置状态。 */
    public MallShopDirectoryConfigurationRepository.View getShopDirectory(SessionIdentityVO actor, String mallId) {
        return read(actor, mallId, () -> shopDirectory.get(mallId));
    }

    /** 保存本商城的店铺资料配置。 */
    public MallShopDirectoryConfigurationRepository.View saveShopDirectory(SessionIdentityVO actor, String mallId,
                                                                          String url, String credential, Boolean bearerEnabled) {
        return write(actor, mallId, () -> shopDirectory.save(mallId, url, credential, bearerEnabled));
    }

    /** 返回 SKU 搜索和复核的配置。 */
    public MallSkuConfigurationRepository.View getSku(SessionIdentityVO actor, String mallId) {
        return read(actor, mallId, () -> sku.get(mallId));
    }

    /** 保存本商城的 SKU 搜索和复核配置。 */
    public MallSkuConfigurationRepository.View saveSku(SessionIdentityVO actor, String mallId, String searchUrl,
                                                        String verifyUrl, String legacyCredential, String searchCredential,
                                                        String verifyCredential, Boolean searchBearerEnabled, Boolean verifyBearerEnabled) {
        return write(actor, mallId, () -> sku.save(mallId, searchUrl, verifyUrl, legacyCredential, searchCredential,
                verifyCredential, searchBearerEnabled, verifyBearerEnabled));
    }

    /** 返回用户资格查询地址和凭证配置状态。 */
    public MallCustomerProfileConfigurationRepository.View getCustomerProfile(SessionIdentityVO actor, String mallId) {
        return read(actor, mallId, () -> customerProfile.get(mallId));
    }

    /** 保存本商城的用户资格查询配置。 */
    public MallCustomerProfileConfigurationRepository.View saveCustomerProfile(SessionIdentityVO actor, String mallId,
                                                                               String url, String credential, Boolean bearerEnabled) {
        return write(actor, mallId, () -> customerProfile.save(mallId, url, credential, bearerEnabled));
    }

    /** 返回本商城的全局 Bearer 开关。 */
    public boolean getBearerPolicy(SessionIdentityVO actor, String mallId) {
        return read(actor, mallId, () -> bearerPolicy.isGlobalEnabled(mallId));
    }

    /** 校验各已登记接口具备凭证后保存全局开关。 */
    public boolean saveBearerPolicy(SessionIdentityVO actor, String mallId, boolean enabled) {
        return write(actor, mallId, () -> bearerPolicy.save(mallId, enabled));
    }

    private <T> T read(SessionIdentityVO actor, String mallId, Supplier<T> operation) {
        access.requireInScope(mallId, ownerScope(actor, MallManagementPermissionEnum.LIST));
        return operation.get();
    }

    private <T> T write(SessionIdentityVO actor, String mallId, Supplier<T> operation) {
        Long ownerAccountId = ownerScope(actor, MallManagementPermissionEnum.RENAME);
        try {
            return access.withLockedConfiguration(mallId, ownerAccountId, operation);
        } catch (MerchantException failure) {
            throw switch (failure.getError()) {
                case INVALID_PARAMETER -> new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER, failure.getMessage());
                case OPS_UNAVAILABLE -> new OpsException(OpsErrorCodeEnum.INTERNAL_ERROR, failure.getMessage());
                default -> new OpsException(OpsErrorCodeEnum.INTERNAL_ERROR);
            };
        }
    }

    private Long ownerScope(SessionIdentityVO actor, MallManagementPermissionEnum permission) {
        if (actor.platform() != OpsPlatformEnum.INTERNAL) {
            throw new OpsException(OpsErrorCodeEnum.FORBIDDEN);
        }
        permission.require(actor);
        return actor.roles().contains(RoleCodeEnum.INTERNAL_DEVELOPER) ? actor.id() : null;
    }
}
