package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.integration.MallBearerPolicyApi;
import groupbuy.ops.api.mall.integration.MallCustomerProfileConfigurationApi;
import groupbuy.ops.api.mall.integration.MallShopDirectoryConfigurationApi;
import groupbuy.ops.api.mall.integration.MallSkuConfigurationApi;
import groupbuy.ops.api.mall.integration.OpsMallServiceConfigurationApi;
import groupbuy.ops.api.mall.integration.ShopAuthorizationConfigurationApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.integration.OpsMallServiceConfigurationCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import static groupbuy.ops.trigger.http.security.OpsSessionInterceptor.requireIdentity;

/** 在已校验的内部会话下受理商城服务接口配置。 */
@RestController
public class OpsMallServiceConfigurationController implements OpsMallServiceConfigurationApi {
    private final OpsMallServiceConfigurationCase configurations;

    public OpsMallServiceConfigurationController(OpsMallServiceConfigurationCase configurations) {
        this.configurations = configurations;
    }

    @Override
    public ResponseEntity<Response<ShopAuthorizationConfigurationApi.ConfigurationView>> getShopAuthorization(String mallId) {
        return ShopAuthorizationConfigurationController.response(configurations.getShopAuthorization(requireIdentity(), mallId));
    }

    @Override
    public ResponseEntity<Response<ShopAuthorizationConfigurationApi.ConfigurationView>> saveShopAuthorization(
            String mallId, ShopAuthorizationConfigurationApi.ConfigurationRequest request) {
        return ShopAuthorizationConfigurationController.response(configurations.saveShopAuthorization(
                requireIdentity(), mallId, request.verificationUrl(), request.credential(), request.bearerEnabled()));
    }

    @Override
    public ResponseEntity<Response<MallShopDirectoryConfigurationApi.ConfigurationView>> getShopDirectory(String mallId) {
        return MallShopDirectoryConfigurationController.response(configurations.getShopDirectory(requireIdentity(), mallId));
    }

    @Override
    public ResponseEntity<Response<MallShopDirectoryConfigurationApi.ConfigurationView>> saveShopDirectory(
            String mallId, MallShopDirectoryConfigurationApi.ConfigurationRequest request) {
        return MallShopDirectoryConfigurationController.response(configurations.saveShopDirectory(
                requireIdentity(), mallId, request.directoryUrl(), request.credential(), request.bearerEnabled()));
    }

    @Override
    public ResponseEntity<Response<MallSkuConfigurationApi.ConfigurationView>> getSku(String mallId) {
        return MallSkuConfigurationController.response(configurations.getSku(requireIdentity(), mallId));
    }

    @Override
    public ResponseEntity<Response<MallSkuConfigurationApi.ConfigurationView>> saveSku(
            String mallId, MallSkuConfigurationApi.ConfigurationRequest request) {
        return MallSkuConfigurationController.response(configurations.saveSku(requireIdentity(), mallId,
                request.searchUrl(), request.verifyUrl(), request.credential(), request.searchCredential(),
                request.verifyCredential(), request.searchBearerEnabled(), request.verifyBearerEnabled()));
    }

    @Override
    public ResponseEntity<Response<MallCustomerProfileConfigurationApi.ConfigurationView>> getCustomerProfile(String mallId) {
        return MallCustomerProfileConfigurationController.response(configurations.getCustomerProfile(requireIdentity(), mallId));
    }

    @Override
    public ResponseEntity<Response<MallCustomerProfileConfigurationApi.ConfigurationView>> saveCustomerProfile(
            String mallId, MallCustomerProfileConfigurationApi.ConfigurationRequest request) {
        return MallCustomerProfileConfigurationController.response(configurations.saveCustomerProfile(
                requireIdentity(), mallId, request.profileUrl(), request.credential(), request.bearerEnabled()));
    }

    @Override
    public ResponseEntity<Response<MallBearerPolicyApi.PolicyView>> getBearerPolicy(String mallId) {
        return MallBearerPolicyController.response(configurations.getBearerPolicy(requireIdentity(), mallId));
    }

    @Override
    public ResponseEntity<Response<MallBearerPolicyApi.PolicyView>> saveBearerPolicy(
            String mallId, MallBearerPolicyApi.PolicyRequest request) {
        return MallBearerPolicyController.response(configurations.saveBearerPolicy(requireIdentity(), mallId, request.globalEnabled()));
    }
}
