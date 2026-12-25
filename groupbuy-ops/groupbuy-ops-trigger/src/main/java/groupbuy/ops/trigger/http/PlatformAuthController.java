package groupbuy.ops.trigger.http;

import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.LoginRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.ActivateRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.CodeResponseDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.EmailCodeRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.EmailRequestDTO;
import groupbuy.ops.api.account.identity.dto.PlatformAuthDTO.LoginResponseDTO;
import groupbuy.ops.api.account.identity.PlatformAuthApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.account.identity.IPlatformAuthCaseService;
import groupbuy.ops.trigger.http.security.BearerAuthorization;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 提供统一登录，按账号归属返回既有工作区会话。 */
@MerchantApiEndpoint
@RestController
public class PlatformAuthController implements PlatformAuthApi {

    @Resource
    private IPlatformAuthCaseService auth;
    @Resource
    private HttpServletRequest request;

    @Override
    public ResponseEntity<Response<LoginResponseDTO>> login(LoginRequestDTO request) {
        return response(loginResponse(auth.login(request.username(), request.password())));
    }

    @Override
    public ResponseEntity<Response<CodeResponseDTO>> sendLoginCode(EmailRequestDTO emailRequest) {
        return response(new CodeResponseDTO(auth.sendLoginCode(emailRequest.email(), request.getRemoteAddr())));
    }

    @Override
    public ResponseEntity<Response<LoginResponseDTO>> loginByEmail(EmailCodeRequestDTO request) {
        return response(loginResponse(auth.loginByEmail(request.email(), request.code())));
    }

    @Override
    public ResponseEntity<Response<LoginResponseDTO>> activate(String authorization, ActivateRequestDTO request) {
        return response(loginResponse(auth.activate(BearerAuthorization.token(authorization), request.password())));
    }

    private static LoginResponseDTO loginResponse(IPlatformAuthCaseService.Login login) {
        return new LoginResponseDTO(login.accountType().name(), login.token(), login.username(), login.email(),
                login.activationToken(), login.shopAccessToken());
    }

    private static <T> ResponseEntity<Response<T>> response(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
