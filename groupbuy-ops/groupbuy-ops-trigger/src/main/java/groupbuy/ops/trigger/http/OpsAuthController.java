package groupbuy.ops.trigger.http;

import cn.dev33.satoken.stp.StpUtil;
import groupbuy.ops.api.OpsResponse;
import groupbuy.ops.api.dto.OpsAuthDTO.CurrentUserResponse;
import groupbuy.ops.api.dto.OpsAuthDTO.LoginRequest;
import groupbuy.ops.api.dto.OpsAuthDTO.LoginResponse;
import groupbuy.ops.domain.system.service.SystemManagementService;
import groupbuy.ops.domain.system.SessionIdentity;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/** 内部操作员的登录、退出及当前权限接口。 */
@RestController
@RequestMapping(OpsWebSecurityConfig.API_BASE + "/auth")
public class OpsAuthController {

    private final SystemManagementService service;

    public OpsAuthController(SystemManagementService service) {
        this.service = service;
    }

    /** 认证成功后创建独立会话，返回令牌及授权信息。 */
    @PostMapping("/login")
    public ResponseEntity<OpsResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        SessionIdentity identity = service.login(request.username(), request.password());
        StpUtil.login(identity.id());
        StpUtil.getTokenSession().set(OpsAuthorization.AUTH_VERSION, Long.toString(identity.authVersion()));
        service.recordLoginSuccess(identity);
        LoginResponse data = new LoginResponse(StpUtil.getTokenValue(), OpsDtoMapper.currentUser(identity));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(OpsResponse.success(data));
    }

    /** 注销当前操作员会话并记录安全操作。 */
    @PostMapping("/logout")
    public OpsResponse<Void> logout(@RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity identity) {
        StpUtil.logout();
        service.logout(identity.id());
        return OpsResponse.success(null);
    }

    /** 返回当前会话拥有的角色、权限码和菜单。 */
    @GetMapping("/me")
    public ResponseEntity<OpsResponse<CurrentUserResponse>> me(
            @RequestAttribute(OpsAuthorization.REQUEST_IDENTITY) SessionIdentity identity) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(OpsResponse.success(OpsDtoMapper.currentUser(identity)));
    }
}
