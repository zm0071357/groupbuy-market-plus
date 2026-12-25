package groupbuy.ops.cases.mall.management;

import groupbuy.ops.domain.mall.management.model.valobj.MallNotificationConfigVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.MallVO;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.account.ops.model.valobj.InternalDeveloperVO;

import java.util.List;

/** 已接入商城管理用例。 */
public interface IMallManagementCaseService {
    /** 查询正式商城列表。 */
    List<MallVO> list(SessionIdentityVO actor, String afterMallId, int limit);

    /** 查询当前账号可访问的商城资料。 */
    MallVO detail(SessionIdentityVO actor, String mallId);

    /** 查询有资质担任商城负责人的内部开发者。 */
    List<InternalDeveloperVO> internalDevelopers(SessionIdentityVO actor, String query, int limit);

    /** 直接登记商城并取得一次性凭证，登记内部商城时绑定首任负责人。 */
    CredentialVO register(SessionIdentityVO actor, String mallId, String name, Long ownerAccountId, MallNotificationConfigVO notify);

    /** 修改商城名称及允许维护的通知通道。 */
    void update(SessionIdentityVO actor, String mallId, String name, MallNotificationConfigVO notify);

    /** 独立保存内部商城的交易通知配置。 */
    void updateNotification(SessionIdentityVO actor, String mallId, MallNotificationConfigVO notify);

    /** 启用或停用商城。 */
    void setEnabled(SessionIdentityVO actor, String mallId, boolean enabled);

    /** 轮换商城凭证。 */
    CredentialVO rotateCredential(SessionIdentityVO actor, String mallId);
}
