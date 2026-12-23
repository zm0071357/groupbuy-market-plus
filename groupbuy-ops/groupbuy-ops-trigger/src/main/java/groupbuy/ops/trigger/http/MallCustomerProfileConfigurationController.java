package groupbuy.ops.trigger.http;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.mall.integration.MallCustomerProfileConfigurationApi;
import groupbuy.ops.cases.mall.integration.MallCustomerProfileConfigurationCase;
import groupbuy.ops.domain.mall.integration.adapter.repository.MallCustomerProfileConfigurationRepository.View;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 在商城开发者会话下读取和保存本商城的老带新用户资格查询服务。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
public class MallCustomerProfileConfigurationController implements MallCustomerProfileConfigurationApi {
    private final MallCustomerProfileConfigurationCase configurations;

    public MallCustomerProfileConfigurationController(MallCustomerProfileConfigurationCase configurations) {
        this.configurations = configurations;
    }

    @Override
    public ResponseEntity<Response<ConfigurationView>> get(String mallId) {
        return response(configurations.get(actor(), mallId));
    }

    @Override
    public ResponseEntity<Response<ConfigurationView>> save(String mallId, ConfigurationRequest request) {
        return response(configurations.save(actor(), mallId, request.profileUrl(), request.credential(), request.bearerEnabled()));
    }

    private static long actor() {
        return MerchantSessionInterceptor.requireIdentity().requireMallApplicantId();
    }

    private static ResponseEntity<Response<ConfigurationView>> response(View view) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new ConfigurationView(view.profileUrl(), view.credentialConfigured(), view.bearerEnabled())));
    }
}
