package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository.EndpointChange;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository.View;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.stereotype.Service;

import java.util.Objects;

import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.CONFIGURATION;

/** 获得商城接入配置权限的开发者管理本商城商品服务。 */
@Service
public class MallSkuConfigurationCase {
    private static final View EMPTY = new View(null, null, false, false, false, false, false);

    private final DeveloperMallService malls;
    private final IDeveloperMallRepository developerMalls;
    private final MallSkuConfigurationRepository configurations;
    private final MallBearerPolicyCase bearerPolicy;

    public MallSkuConfigurationCase(DeveloperMallService malls, IDeveloperMallRepository developerMalls,
                                    MallSkuConfigurationRepository configurations,
                                    MallBearerPolicyCase bearerPolicy) {
        this.malls = malls;
        this.developerMalls = developerMalls;
        this.configurations = configurations;
        this.bearerPolicy = bearerPolicy;
    }

    /** 查询当前商城的地址及凭证状态。 */
    public View get(long actor, String mallId) {
        malls.requirePermission(mallId, actor, CONFIGURATION);
        return get(mallId);
    }

    boolean allowsAddress(String mallId, String url) {
        return configurations.allowsAddress(mallId, url);
    }

    View get(String mallId) {
        return configurations.findView(mallId).orElse(EMPTY);
    }

    /** 授权后保存独立的搜索与复核配置，省略地址时沿用原地址。 */
    public View save(long actor, String mallId, String searchUrl, String verifyUrl, String legacyCredential,
                     String searchCredential, String verifyCredential, Boolean searchBearerEnabled, Boolean verifyBearerEnabled) {
        return developerMalls.withLockedMall(mallId, mall -> {
            malls.requirePermission(mallId, actor, CONFIGURATION);
            long revision = developerMalls.serviceConfigRevision(mallId);
            var saved = save(mallId, searchUrl, verifyUrl, legacyCredential,
                    searchCredential, verifyCredential, searchBearerEnabled, verifyBearerEnabled);
            developerMalls.advanceServiceConfigRevision(mallId, revision);
            return saved;
        });
    }

    View save(String mallId, String searchUrl, String verifyUrl, String legacyCredential,
              String searchCredential, String verifyCredential, Boolean searchBearerEnabled, Boolean verifyBearerEnabled) {
        View previous = configurations.findView(mallId).orElse(EMPTY);
        String searchAddress = searchUrl != null ? searchUrl : previous.searchUrl();
        String verifyAddress = verifyUrl != null ? verifyUrl : previous.verifyUrl();
        if (searchAddress == null && verifyAddress == null) {
            throw invalid("请至少填写一个商品服务地址");
        }
        boolean legacyRequest = legacyCredential != null;
        if (legacyRequest && (searchAddress == null || verifyAddress == null
                || searchCredential != null || verifyCredential != null
                || (!previous.equals(EMPTY) && !previous.legacySharedCredential()))) {
            throw invalid("请分别提交 SKU 搜索和复核的凭证");
        }
        String nextSearchCredential = legacyRequest ? legacyCredential : searchCredential;
        String nextVerifyCredential = legacyRequest ? legacyCredential : verifyCredential;
        boolean globalEnabled = bearerPolicy.isGlobalEnabled(mallId);
        var search = MallEndpointBearerChange.resolve("SKU 搜索", searchAddress, nextSearchCredential,
                searchBearerEnabled, previous.searchUrl(), previous.searchBearerEnabled(),
                previous.searchCredentialConfigured(), globalEnabled);
        var verify = MallEndpointBearerChange.resolve("SKU 复核", verifyAddress, nextVerifyCredential,
                verifyBearerEnabled, previous.verifyUrl(), previous.verifyBearerEnabled(),
                previous.verifyCredentialConfigured(), globalEnabled);
        boolean updateSearch = searchUrl != null || nextSearchCredential != null || searchBearerEnabled != null;
        boolean updateVerify = verifyUrl != null || nextVerifyCredential != null || verifyBearerEnabled != null;
        boolean keepSharedMode = legacyRequest || (previous.legacySharedCredential()
                && nextSearchCredential == null && nextVerifyCredential == null
                && Objects.equals(searchAddress, previous.searchUrl()) && Objects.equals(verifyAddress, previous.verifyUrl()));
        if (updateSearch || updateVerify) {
            configurations.save(mallId,
                    updateSearch ? new EndpointChange(searchAddress, search.enabled(), nextSearchCredential, search.retainCredential()) : null,
                    updateVerify ? new EndpointChange(verifyAddress, verify.enabled(), nextVerifyCredential, verify.retainCredential()) : null,
                    keepSharedMode);
        }
        return new View(searchAddress, verifyAddress, search.hasCredential(nextSearchCredential),
                verify.hasCredential(nextVerifyCredential), search.enabled(), verify.enabled(), keepSharedMode);
    }

    private static MerchantException invalid(String message) {
        return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, message);
    }
}
