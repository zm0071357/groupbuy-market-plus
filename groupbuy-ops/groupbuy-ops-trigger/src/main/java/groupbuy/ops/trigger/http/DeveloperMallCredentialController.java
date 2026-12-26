package groupbuy.ops.trigger.http;

import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.WebhookChangeDTO;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.WebhookStatusDTO;
import groupbuy.ops.api.mall.developer.dto.DeveloperMallDTO.WebhookSecretDTO;
import groupbuy.ops.api.mall.management.dto.MallManagementDTO.CredentialResponseDTO;
import groupbuy.ops.api.mall.developer.DeveloperMallCredentialApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.mall.developer.DeveloperMallCredentialCaseService;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 读取当前开发者身份并一次性返回新签发的商城凭证。 */
@MerchantFeatureComponent
@MerchantApiEndpoint
@RestController
public class DeveloperMallCredentialController implements DeveloperMallCredentialApi {

    private final DeveloperMallCredentialCaseService credentials;

    public DeveloperMallCredentialController(DeveloperMallCredentialCaseService credentials) {
        this.credentials = credentials;
    }

    @Override
    public ResponseEntity<Response<CredentialResponseDTO>> issue(String mallId) {
        long accountId = MerchantSessionInterceptor.requireIdentity().requireMallApplicantId();
        var credential = credentials.issue(accountId, mallId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new CredentialResponseDTO(credential.mallId(), credential.token())));
    }

    @Override
    public ResponseEntity<Response<WebhookStatusDTO>> webhookStatus(String mallId) {
        var status = credentials.webhookStatus(MerchantSessionInterceptor.requireIdentity().requireMallApplicantId(), mallId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(new WebhookStatusDTO(
                status.revision(), status.activeVersion(), status.pending(), status.legacy(), status.ready(), status.changedAt())));
    }

    @Override
    public ResponseEntity<Response<WebhookSecretDTO>> generateWebhook(String mallId, WebhookChangeDTO request) {
        long accountId = MerchantSessionInterceptor.requireIdentity().requireMallApplicantId();
        var issued = credentials.generateWebhook(accountId, mallId, request.revision());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(new WebhookSecretDTO(issued.version(), issued.secret())));
    }

    @Override
    public ResponseEntity<Response<Void>> activateWebhook(String mallId, WebhookChangeDTO request) {
        long accountId = MerchantSessionInterceptor.requireIdentity().requireMallApplicantId();
        credentials.activateWebhook(accountId, mallId, request.revision());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(null));
    }
}
