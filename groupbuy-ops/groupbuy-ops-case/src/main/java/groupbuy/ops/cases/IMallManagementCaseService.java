package groupbuy.ops.cases;

import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.MallVO;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;

import java.util.List;

/** 已接入商城管理用例。 */
public interface IMallManagementCaseService {
    /** 查询正式商城列表。 */
    List<MallVO> list(SessionIdentityVO actor, String afterMallId, int limit);

    /** 直接登记商城并取得一次性凭证。 */
    CredentialVO register(SessionIdentityVO actor, String mallId, String name);

    /** 修改商城名称。 */
    void rename(SessionIdentityVO actor, String mallId, String name);

    /** 启用或停用商城。 */
    void setEnabled(SessionIdentityVO actor, String mallId, boolean enabled);

    /** 轮换商城凭证。 */
    CredentialVO rotateCredential(SessionIdentityVO actor, String mallId);
}
