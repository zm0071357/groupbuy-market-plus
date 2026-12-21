package groupbuy.ops.domain.shop.access.adapter.port;

import groupbuy.ops.domain.shop.access.model.valobj.ShopSsoGrant;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import java.util.Optional;

/** 单次跳转凭证和单店会话的暂存及生命周期。 */
public interface ShopSsoTokenPort {
    int LAUNCH_VALIDITY_SECONDS = 60;
    int WORKSPACE_IDLE_TIMEOUT_SECONDS = 1800;

    String issueLaunch(ShopSsoGrant grant);

    Optional<ShopSsoGrant> findLaunch(String launchCode);

    String newWorkspaceToken();

    /** 原子消费跳转凭证并创建工作区会话，凭证已失效时拒绝。 */
    void exchange(String launchCode, String workspaceToken, ShopWorkspaceSession session);

    Optional<ShopWorkspaceSession> findSession(String workspaceToken);

    /** 延长有效期，凭证已过期或撤销时不重建。 */
    void renew(String workspaceToken);

    void revoke(String workspaceToken);
}
