package groupbuy.ops.cases;

import groupbuy.ops.domain.mall.adapter.port.ICoreMallRegistrationPort.MallRegistrationCredentialVO;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;

import java.util.List;

/** 编排商城申请、运营审核、联调及开通。 */
public interface IMallOnboardingCaseService {
    /** 首次提交无需商城编号，重试按可信申请人及幂等键定位。 */
    MallApplicationEntity submit(String applicant, String key, MallApplicationDetailsVO details);

    /** 按编号分页返回当前申请人的申请。 */
    List<MallApplicationEntity> applicantList(String applicant, long afterId, int limit);

    /** 仅查询当前申请人名下的指定申请。 */
    MallApplicationEntity applicantDetail(String applicant, long id);

    /** 补交已驳回的申请，沿用原申请编号。 */
    MallApplicationEntity resubmit(String applicant, long id, long version, MallApplicationDetailsVO details);

    /** 为本人待开通申请更新回调地址。 */
    MallApplicationEntity updateCallback(String applicant, long id, long version, String callbackUrl);

    /** 运营按状态和申请编号分页查看。 */
    List<MallApplicationEntity> opsList(SessionIdentityVO actor, String status, long afterId, int limit);

    /** 查询运营人员有权查看的指定申请。 */
    MallApplicationEntity opsDetail(SessionIdentityVO actor, long id);

    /** 审核通过及分配编号与审核历史一起提交。 */
    MallApplicationEntity approve(SessionIdentityVO actor, long id, long version);

    /** 驳回申请并保存此次审核原因。 */
    MallApplicationEntity reject(SessionIdentityVO actor, long id, long version, String reason);

    /** 保存当前地址的联调结果及运营审计。 */
    MallApplicationEntity commission(SessionIdentityVO actor, long id, long version, boolean passed, String note);

    /** 超管先冻结开通资料，核心确认后使用另一个本地事务写回。 */
    MallRegistrationCredentialVO open(SessionIdentityVO actor, long id, long version);
}
