package groupbuy.ops.api.mall.developer;

import groupbuy.ops.api.mall.management.dto.MallManagementDTO.CredentialResponseDTO;
import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import static groupbuy.ops.api.mall.management.dto.MallManagementDTO.MALL_ID_PATTERN;

/** 开发者中心的商城接口凭证管理。 */
@RequestMapping(DeveloperMallApi.BASE)
public interface DeveloperMallCredentialApi {

    /** 签发并在本次响应中展示凭证，旧凭证立即失效。 */
    @PostMapping("/{mallId}/credential")
    ResponseEntity<Response<CredentialResponseDTO>> issue(
            @Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId);
}
