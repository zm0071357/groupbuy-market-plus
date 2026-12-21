package groupbuy.ops.domain.mall.operations.adapter.port;

import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession.Grant;

import java.util.Optional;

/** 商城级跳转凭证和会话的存取，单店会话不能通过此端口鉴权。 */
public interface MallOperationsTokenPort {
    /** 保存一张商城运营跳转凭证。 */
    String issueOperationsLaunch(Grant grant);

    /** 查找仍可兑换的商城运营授权。 */
    Optional<Grant> findOperationsLaunch(String launchCode);

    /** 分配新的不透明工作区会话标识。 */
    String newWorkspaceToken();

    /** 一次性消费商城运营跳转凭证，原子建立运营会话。 */
    void exchangeOperations(String launchCode, String workspaceToken, MallOperationsSession session);

    /** 读取仍未失效的商城运营会话。 */
    Optional<MallOperationsSession> findOperationsSession(String workspaceToken);

    /** 延长仍有效的商城运营会话空闲时间。 */
    void renewOperations(String workspaceToken);

    /** 撤销商城运营会话。 */
    void revokeOperations(String workspaceToken);
}
