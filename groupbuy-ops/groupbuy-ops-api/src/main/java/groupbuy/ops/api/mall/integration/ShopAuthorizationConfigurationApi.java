package groupbuy.ops.api.mall.integration;

import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 商城开发者管理店铺授权核验配置。 */
@RequestMapping(DeveloperMallApi.BASE + "/{mallId}/shop-authorization")
public interface ShopAuthorizationConfigurationApi {

    /** 查询可展示的核验配置。 */
    @GetMapping
    ResponseEntity<Response<ConfigurationView>> get(@PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 保存核验地址，支持单独调整 Bearer 开关。 */
    @PutMapping
    ResponseEntity<Response<ConfigurationView>> save(@PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
                                                      @Valid @RequestBody ConfigurationRequest request);

    /** HTTPS 核验地址及可选的 Bearer 开关和凭证。 */
    record ConfigurationRequest(@NotBlank @Size(max = 1024) String verificationUrl,
                                @Size(min = 32, max = 512) String credential, Boolean bearerEnabled) {
        @Override
        public String toString() {
            return "ConfigurationRequest[credential=protected]";
        }
    }

    /** 凭证已配置时只返回存在标记。 */
    record ConfigurationView(String verificationUrl, boolean credentialConfigured, boolean bearerEnabled) {}
}
