package groupbuy.ops.trigger.http;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.CurrentUserResponseDTO;
import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.LoginRequestDTO;
import groupbuy.ops.api.account.ops.dto.OpsAuthDTO.LoginResponseDTO;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import groupbuy.ops.cases.account.ops.IOpsSystemCaseService;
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
    private IOpsSystemCaseService system;

    @Override
    public ResponseEntity<Response<LoginResponseDTO>> login(LoginRequestDTO request, String requestedPlatform) {
        OpsPlatformEnum platform = OpsSessionInterceptor.requestedPlatform(requestedPlatform);
        var login = platform == OpsPlatformEnum.EXTERNAL
                ? system.login(request.username(), request.password())
                : system.login(request.username(), request.password(), platform);
        var data = new LoginResponseDTO(login.token(), OpsDtoAssembler.currentUser(login.user(), login.verifiedEmail()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Response.success(data));
    }

    @Override
    public ResponseEntity<Response<CurrentUserResponseDTO>> me() {
        var account = system.sessionAccount(OpsSessionInterceptor.requireIdentity());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Response.success(OpsDtoAssembler.currentUser(account.user(), account.verifiedEmail())));
    }

    @Override
    public Response<Void> logout(String authorization) {
        system.logout(BearerAuthorization.token(authorization), OpsSessionInterceptor.requireIdentity());
        return Response.success(null);
    }
}
