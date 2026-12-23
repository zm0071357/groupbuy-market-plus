package groupbuy.ops.trigger.http;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.mall.integration.MallSkuConfigurationApi;
import groupbuy.ops.cases.mall.integration.MallSkuConfigurationCase;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallSkuConfigurationRepository.View;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 通过已登录的商城开发者账户读取和更新本商城商品服务。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
public class MallSkuConfigurationController implements MallSkuConfigurationApi {
    private final MallSkuConfigurationCase configurations;

    public MallSkuConfigurationController(MallSkuConfigurationCase configurations) {
        this.configurations = configurations;
    }

    @Override
    public ResponseEntity<Response<ConfigurationView>> get(String mallId) {
        return response(configurations.get(actor(), mallId));
    }

    @Override
    public ResponseEntity<Response<ConfigurationView>> save(String mallId, ConfigurationRequest request) {
        return response(configurations.save(actor(), mallId, request.searchUrl(), request.verifyUrl(), request.credential(),
                request.searchCredential(), request.verifyCredential(), request.searchBearerEnabled(), request.verifyBearerEnabled()));
    }

    private static long actor() {
        return MerchantSessionInterceptor.requireIdentity().requireMallApplicantId();
    }

    private static ResponseEntity<Response<ConfigurationView>> response(View view) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(
                new ConfigurationView(view.searchUrl(), view.verifyUrl(), view.searchCredentialConfigured() && view.verifyCredentialConfigured(),
                        view.searchCredentialConfigured(), view.verifyCredentialConfigured(),
                        view.searchBearerEnabled(), view.verifyBearerEnabled())));
    }
}
