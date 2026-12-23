package groupbuy.ops.api.mall.integration;

import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 管理当前商城的全局出站 Bearer 设置。 */
@RequestMapping(DeveloperMallApi.BASE + "/{mallId}/bearer-policy")
public interface MallBearerPolicyApi {
    /** 读取全局开关。 */
    @GetMapping
    ResponseEntity<Response<PolicyView>> get(@PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId);

    /** 保存全局开关。 */
    @PutMapping
    ResponseEntity<Response<PolicyView>> save(@PathVariable("mallId") @Pattern(regexp = MALL_ID_PATTERN) String mallId,
                                               @Valid @RequestBody PolicyRequest request);

    /** 全局开关，必须显式传入。 */
    record PolicyRequest(@NotNull Boolean globalEnabled) {}

    /** 当前全局开关。关闭时各接口执行自己的设置。 */
    record PolicyView(boolean globalEnabled) {}
}
