package groupbuy.ops.trigger.http;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.api.account.merchant.MerchantAuthApi;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.CurrentUserResponseDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.LoginRequestDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.LoginResponseDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.RegisterRequestDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.RegistrationCodeRequestDTO;
import groupbuy.ops.api.account.merchant.dto.MerchantAuthDTO.RegistrationCodeResponseDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.account.merchant.IMerchantAuthCaseService;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.trigger.http.exception.MerchantApiEndpoint;
import groupbuy.ops.trigger.http.security.BearerAuthorization;
import groupbuy.ops.trigger.http.security.MerchantSessionInterceptor;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 接收商家平台注册及登录请求，将协议数据映射为认证用例输入。 */
@MerchantApiEndpoint
@MerchantFeatureComponent
@RestController
public class MerchantAuthController implements MerchantAuthApi {

    @Resource
    private IMerchantAuthCaseService auth;
    @Resource
    private HttpServletRequest servletRequest;

    @Override
    public ResponseEntity<Response<RegistrationCodeResponseDTO>> sendRegistrationCode(RegistrationCodeRequestDTO request) {
        int retryAfter = auth.sendRegistrationCode(request.email(), servletRequest.getRemoteAddr());
        return response(new RegistrationCodeResponseDTO(retryAfter));
    }

    @Override
    public ResponseEntity<Response<LoginResponseDTO>> register(RegisterRequestDTO request) {
        var session = auth.register(request.email(), request.verificationCode(), request.password());
        return response(new LoginResponseDTO(session.token(), currentUser(session.identity()), session.identity().username()));
    }

    @Override
    public ResponseEntity<Response<LoginResponseDTO>> login(LoginRequestDTO request) {
        var session = auth.login(request.email(), request.password());
        return response(new LoginResponseDTO(session.token(), currentUser(session.identity()), session.identity().username()));
    }

    @Override
    public ResponseEntity<Response<Void>> resendRegistrationNotice(LoginRequestDTO request) {
        auth.resendRegistrationNotice(request.email(), request.password());
        return response(null);
    }

    @Override
    public ResponseEntity<Response<CurrentUserResponseDTO>> me() {
        return response(currentUser(MerchantSessionInterceptor.requireIdentity()));
    }

    @Override
    public ResponseEntity<Response<Void>> logout(String authorization) {
        auth.logout(BearerAuthorization.token(authorization));
        return response(null);
    }

    private static CurrentUserResponseDTO currentUser(MerchantIdentityVO identity) {
        String landingPath = identity.role().canApplyForMallOnboarding() ? "/onboarding" : "/shops";
        return new CurrentUserResponseDTO(identity.accountId(), identity.email(), identity.role().name(), landingPath, identity.username());
    }

    private static <T> ResponseEntity<Response<T>> response(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
