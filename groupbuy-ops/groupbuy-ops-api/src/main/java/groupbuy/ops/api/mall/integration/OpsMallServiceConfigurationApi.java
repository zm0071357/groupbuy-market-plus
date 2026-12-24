package groupbuy.ops.api.mall.integration;

import groupbuy.ops.api.mall.management.OpsMallManagementApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 内部平台管理体系内商城调用接口及鉴权配置。 */
@RequestMapping(OpsMallManagementApi.BASE + "/{mallId}")
public interface OpsMallServiceConfigurationApi {
    /** 读取店铺授权核验。 */
    @GetMapping("/shop-authorization")
    ResponseEntity<Response<ShopAuthorizationConfigurationApi.ConfigurationView>> getShopAuthorization(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 保存店铺授权核验。 */
    @PutMapping("/shop-authorization")
    ResponseEntity<Response<ShopAuthorizationConfigurationApi.ConfigurationView>> saveShopAuthorization(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
            @Valid @RequestBody ShopAuthorizationConfigurationApi.ConfigurationRequest request);

    /** 读取店铺资料服务。 */
    @GetMapping("/shop-directory")
    ResponseEntity<Response<MallShopDirectoryConfigurationApi.ConfigurationView>> getShopDirectory(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 保存店铺资料服务。 */
    @PutMapping("/shop-directory")
    ResponseEntity<Response<MallShopDirectoryConfigurationApi.ConfigurationView>> saveShopDirectory(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
            @Valid @RequestBody MallShopDirectoryConfigurationApi.ConfigurationRequest request);

    /** 读取 SKU 搜索和复核。 */
    @GetMapping("/sku-service")
    ResponseEntity<Response<MallSkuConfigurationApi.ConfigurationView>> getSku(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 保存 SKU 搜索和复核。 */
    @PutMapping("/sku-service")
    ResponseEntity<Response<MallSkuConfigurationApi.ConfigurationView>> saveSku(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
            @Valid @RequestBody MallSkuConfigurationApi.ConfigurationRequest request);

    /** 读取用户资格查询。 */
    @GetMapping("/customer-profile-service")
    ResponseEntity<Response<MallCustomerProfileConfigurationApi.ConfigurationView>> getCustomerProfile(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 保存用户资格查询。 */
    @PutMapping("/customer-profile-service")
    ResponseEntity<Response<MallCustomerProfileConfigurationApi.ConfigurationView>> saveCustomerProfile(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
            @Valid @RequestBody MallCustomerProfileConfigurationApi.ConfigurationRequest request);

    /** 读取全局 Bearer 开关。 */
    @GetMapping("/bearer-policy")
    ResponseEntity<Response<MallBearerPolicyApi.PolicyView>> getBearerPolicy(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 保存全局 Bearer 开关。 */
    @PutMapping("/bearer-policy")
    ResponseEntity<Response<MallBearerPolicyApi.PolicyView>> saveBearerPolicy(
            @PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
            @Valid @RequestBody MallBearerPolicyApi.PolicyRequest request);
}
