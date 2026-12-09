package groupbuy.ops.trigger.http;

import groupbuy.merchant.trigger.http.exception.MerchantApiController;
import groupbuy.ops.api.dto.PlatformAuthDTO.CodeResponseDTO;
import groupbuy.ops.api.dto.PlatformAuthDTO.EmailCodeRequestDTO;
import groupbuy.ops.api.dto.PlatformAuthDTO.EmailRequestDTO;
import groupbuy.ops.api.identity.OperatorEmailApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.identity.IPlatformAuthCase;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 将已登录操作员的邮箱验证请求交给认证用例。 */
@MerchantApiController
@RestController
public class OperatorEmailController implements OperatorEmailApi {

    @Resource
    private IPlatformAuthCase auth;
    @Resource
    private HttpServletRequest request;

    @Override
    public ResponseEntity<Response<CodeResponseDTO>> send(EmailRequestDTO email) {
        int retryAfter = auth.sendOperatorBindingCode(
                OpsSessionInterceptor.requireIdentity(), email.email(), request.getRemoteAddr());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(new CodeResponseDTO(retryAfter)));
    }

    @Override
    public ResponseEntity<Response<Void>> bind(EmailCodeRequestDTO email) {
        auth.bindOperatorEmail(OpsSessionInterceptor.requireIdentity(), email.email(), email.code());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(null));
    }
}
