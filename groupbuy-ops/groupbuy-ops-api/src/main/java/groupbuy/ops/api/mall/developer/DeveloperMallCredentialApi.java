package groupbuy.ops.api.mall.developer;

import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.WebhookChangeDTO;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.WebhookStatusDTO;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.WebhookSecretDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.CredentialResponseDTO;
import groupbuy.ops.api.mall.developer.DeveloperMallApi;
import groupbuy.ops.api.response.Response;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    /** 读取本商城回调密钥版本。 */
    @GetMapping("/{mallId}/webhook-key")
    ResponseEntity<Response<WebhookStatusDTO>> webhookStatus(
            @Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId);

    /** 生成或替换待启用密钥。 */
    @PostMapping("/{mallId}/webhook-key/generate")
    ResponseEntity<Response<WebhookSecretDTO>> generateWebhook(
            @Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
            @Valid @RequestBody WebhookChangeDTO request);

    /** 商城部署完成后显式切换版本。 */
    @PostMapping("/{mallId}/webhook-key/activate")
    ResponseEntity<Response<Void>> activateWebhook(
            @Pattern(regexp = MALL_ID_PATTERN) @PathVariable("mallId") String mallId,
            @Valid @RequestBody WebhookChangeDTO request);
}
