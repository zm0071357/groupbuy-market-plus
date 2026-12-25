package groupbuy.ops.cases.mall.developer;

import groupbuy.ops.domain.mall.developer.model.entity.DeveloperMallTransferEntity;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService.Page;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;

/** 编排平台运营人员的商城归属申诉查询与核验。 */
public interface IOpsDeveloperMallRecoveryCaseService {

    /** 按运营人员的审核权限分页查询申诉。 */
    Page<DeveloperMallTransferEntity> recoveryRequests(SessionIdentityVO actor, String status, long after, int limit);

    /** 核验申诉并记录审核人及意见。 */
    void reviewRecovery(SessionIdentityVO actor, long id, boolean approved, String reason);
}
