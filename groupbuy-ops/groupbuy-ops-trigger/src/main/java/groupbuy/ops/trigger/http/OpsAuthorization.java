package groupbuy.ops.trigger.http;

import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import groupbuy.ops.domain.system.service.SystemManagementService;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.SessionIdentity;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.List;

/** 读取操作员当前授权，并将已校验的会话映射到 Sa-Token 权限检查。 */
@Component
public class OpsAuthorization implements StpInterface {

    static final String REQUEST_IDENTITY = "groupbuy.ops.identity";
    static final String AUTH_VERSION = "groupbuy.ops.authVersion";

    private final SystemManagementService service;

    public OpsAuthorization(SystemManagementService service) {
        this.service = service;
    }

    /** 检查会话版本和账号状态，账号变更后要求重新登录。 */
    public SessionIdentity verifySession() {
        long userId = StpUtil.getLoginIdAsLong();
        SessionIdentity identity;
        try {
            identity = service.session(userId);
        } catch (OpsException failure) {
            if (failure.getError() == OpsError.UNAUTHENTICATED) {
                StpUtil.logout();
            }
            throw failure;
        }
        String tokenVersion = StpUtil.getTokenSession().getString(AUTH_VERSION);
        if (!Long.toString(identity.authVersion()).equals(tokenVersion)) {
            StpUtil.logout();
            throw new OpsException(OpsError.UNAUTHENTICATED);
        }
        return identity;
    }

    /** 返回当前请求中已校验的操作权限码。 */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        SessionIdentity identity = requestIdentity(loginId);
        return identity == null ? List.of() : identity.permissions().stream().map(PermissionGrant::code).toList();
    }

    /** 返回当前请求中已校验的角色编码。 */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        SessionIdentity identity = requestIdentity(loginId);
        return identity == null ? List.of() : identity.roles().stream().map(Enum::name).toList();
    }

    private SessionIdentity requestIdentity(Object loginId) {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes != null && attributes.getAttribute(REQUEST_IDENTITY, RequestAttributes.SCOPE_REQUEST)
                instanceof SessionIdentity identity && Long.toString(identity.id()).equals(String.valueOf(loginId))) {
            return identity;
        }
        return null;
    }
}
