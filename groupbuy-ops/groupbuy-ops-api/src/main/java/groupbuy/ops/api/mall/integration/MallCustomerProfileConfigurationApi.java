package groupbuy.ops.api.mall.integration;

import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 商城开发者管理老带新用户资格查询服务的配置接口。 */
@RequestMapping(DeveloperMallApi.BASE + "/{mallId}/customer-profile-service")
public interface MallCustomerProfileConfigurationApi {
    /** 查询当前老带新用户资格查询地址。 */
    @GetMapping
    ResponseEntity<Response<ConfigurationView>> get(@PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 变更老带新用户资格查询服务地址或凭证。 */
    @PutMapping
    ResponseEntity<Response<ConfigurationView>> save(@PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
                                                      @Valid @RequestBody ConfigurationRequest request);

    /** 已批准的 HTTPS 地址及可选的 Bearer 开关和凭证。 */
    record ConfigurationRequest(@NotBlank @Size(max = 1024) String profileUrl,
                                @Size(min = 32, max = 512) String credential, Boolean bearerEnabled) {
        @Override
        public String toString() {
            return "CustomerProfileConfigurationRequest[credential=protected]";
        }
    }

    /** 公开地址及凭证是否存在。 */
    record ConfigurationView(String profileUrl, boolean credentialConfigured, boolean bearerEnabled) {}
}
