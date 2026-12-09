package groupbuy.merchant.trigger.http;

import groupbuy.merchant.api.account.MerchantAuthApi;
import groupbuy.merchant.api.dto.MerchantAuthDTO.CurrentUserResponseDTO;
import groupbuy.merchant.api.dto.MerchantAuthDTO.LoginRequestDTO;
import groupbuy.merchant.api.dto.MerchantAuthDTO.LoginResponseDTO;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegisterRequestDTO;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegistrationCodeRequestDTO;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegistrationCodeResponseDTO;
import groupbuy.merchant.api.response.Response;
import groupbuy.merchant.cases.account.IMerchantAuthCase;
import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;
import groupbuy.merchant.trigger.http.exception.MerchantApiController;
import groupbuy.merchant.trigger.http.security.BearerAuthorization;
import groupbuy.merchant.trigger.http.security.MerchantSessionInterceptor;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 接收商家平台注册及登录请求，将协议数据映射为认证用例输入。 */
@MerchantApiController
@RestController
public class MerchantAuthController implements MerchantAuthApi {

    @Resource
    private IMerchantAuthCase auth;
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

    private static CurrentUserResponseDTO currentUser(MerchantIdentity identity) {
        String landingPath = identity.role().canApplyForMallOnboarding() ? "/onboarding" : "/";
        return new CurrentUserResponseDTO(identity.accountId(), identity.email(), identity.role().name(), landingPath, identity.username());
    }

    private static <T> ResponseEntity<Response<T>> response(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
