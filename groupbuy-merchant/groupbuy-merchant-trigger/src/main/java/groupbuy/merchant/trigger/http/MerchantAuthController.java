package groupbuy.merchant.trigger.http;

import groupbuy.merchant.api.account.MerchantAuthApi;
import groupbuy.merchant.api.dto.MerchantAuthDTO.CurrentUserResponse;
import groupbuy.merchant.api.dto.MerchantAuthDTO.LoginRequest;
import groupbuy.merchant.api.dto.MerchantAuthDTO.LoginResponse;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegisterRequest;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegistrationCodeRequest;
import groupbuy.merchant.api.dto.MerchantAuthDTO.RegistrationCodeResponse;
import groupbuy.merchant.api.response.Response;
import groupbuy.merchant.cases.account.MerchantAuthCase;
import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;
import groupbuy.merchant.trigger.http.security.BearerAuthorization;
import groupbuy.merchant.trigger.http.security.MerchantSessionInterceptor;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 接收商家平台注册及登录请求，将协议数据映射为认证用例输入。 */
@RestController
public class MerchantAuthController implements MerchantAuthApi {

    @Resource
    private MerchantAuthCase auth;
    @Resource
    private HttpServletRequest servletRequest;

    @Override
    public ResponseEntity<Response<RegistrationCodeResponse>> sendRegistrationCode(RegistrationCodeRequest request) {
        int retryAfter = auth.sendRegistrationCode(request.email(), servletRequest.getRemoteAddr());
        return response(new RegistrationCodeResponse(retryAfter));
    }

    @Override
    public ResponseEntity<Response<LoginResponse>> register(RegisterRequest request) {
        var session = auth.register(request.email(), request.verificationCode(), request.password());
        return response(new LoginResponse(session.token(), currentUser(session.identity())));
    }

    @Override
    public ResponseEntity<Response<LoginResponse>> login(LoginRequest request) {
        var session = auth.login(request.email(), request.password());
        return response(new LoginResponse(session.token(), currentUser(session.identity())));
    }

    @Override
    public ResponseEntity<Response<CurrentUserResponse>> me() {
        return response(currentUser(MerchantSessionInterceptor.requireIdentity()));
    }

    @Override
    public ResponseEntity<Response<Void>> logout(String authorization) {
        auth.logout(BearerAuthorization.token(authorization));
        return response(null);
    }

    private static CurrentUserResponse currentUser(MerchantIdentity identity) {
        String landingPath = identity.role().canApplyForMallOnboarding() ? "/onboarding" : "/";
        return new CurrentUserResponse(identity.accountId(), identity.email(), identity.role().name(), landingPath);
    }

    private static <T> ResponseEntity<Response<T>> response(T data) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }
}
