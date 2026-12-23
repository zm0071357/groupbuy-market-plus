package groupbuy.ops.api.mall.integration;

import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 商城商品搜索和复核的接入配置。 */
@RequestMapping(DeveloperMallApi.BASE + "/{mallId}/sku-service")
public interface MallSkuConfigurationApi {
    /** 获取当前商城的商品服务地址及凭证状态。 */
    @GetMapping
    ResponseEntity<Response<ConfigurationView>> get(@PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 更新商品服务设置，支持分别提交搜索及复核的配置。 */
    @PutMapping
    ResponseEntity<Response<ConfigurationView>> save(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
            @Valid @RequestBody ConfigurationRequest request);

    /** 省略地址或开关时沿用该端点原配置，credential 为旧客户端的共用凭证字段。 */
    record ConfigurationRequest(@Size(min = 1, max = 1024) String searchUrl,
                                @Size(min = 1, max = 1024) String verifyUrl,
                                @Size(min = 32, max = 512) String credential,
                                @Size(min = 32, max = 512) String searchCredential,
                                @Size(min = 32, max = 512) String verifyCredential,
                                Boolean searchBearerEnabled, Boolean verifyBearerEnabled) {
        @Override
        public String toString() {
            return "MallSkuConfigurationRequest[credential=protected]";
        }
    }

    /** 可向开发者展示的商品服务配置。 */
    record ConfigurationView(String searchUrl, String verifyUrl, boolean credentialConfigured,
                             boolean searchCredentialConfigured, boolean verifyCredentialConfigured,
                             boolean searchBearerEnabled, boolean verifyBearerEnabled) {}
}
