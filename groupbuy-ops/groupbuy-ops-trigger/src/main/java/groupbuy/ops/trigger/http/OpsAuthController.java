package groupbuy.ops.trigger.http;

import groupbuy.ops.api.dto.OpsAuthDTO.CurrentUserResponse;
import groupbuy.ops.api.dto.OpsAuthDTO.LoginRequest;
import groupbuy.ops.api.dto.OpsAuthDTO.LoginResponse;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.system.OpsAuthApi;
import groupbuy.ops.cases.system.IOpsSystemCase;
import groupbuy.ops.trigger.http.security.BearerAuthorization;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import jakarta.annotation.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** 将运营认证的 HTTP 协议转交给系统管理用例。 */
@RestController
public class OpsAuthController implements OpsAuthApi {

    @Resource
    private IOpsSystemCase system;

    @Override
    public ResponseEntity<Response<LoginResponse>> login(LoginRequest request) {
        var login = system.login(request.username(), request.password());
        var data = new LoginResponse(login.token(), OpsDtoAssembler.currentUser(login.user()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }

    @Override
    public ResponseEntity<Response<CurrentUserResponse>> me() {
        var user = system.sessionView(OpsSessionInterceptor.requireIdentity());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(OpsDtoAssembler.currentUser(user)));
    }

    @Override
    public Response<Void> logout(String authorization) {
        system.logout(BearerAuthorization.token(authorization), OpsSessionInterceptor.requireIdentity());
        return Response.success(null);
    }
}
