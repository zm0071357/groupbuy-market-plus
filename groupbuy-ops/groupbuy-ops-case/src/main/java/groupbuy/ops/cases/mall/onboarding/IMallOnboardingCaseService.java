package groupbuy.ops.cases.mall.onboarding;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.domain.mall.onboarding.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationDetailsVO;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;

import java.util.List;

/** 编排商城申请、运营审核与登记。 */
public interface IMallOnboardingCaseService {
    /** 首次提交无需商城编号，重试按可信申请人及幂等键定位。 */
    MallApplicationEntity submit(MallApplicationActorVO applicant, String key, MallApplicationDetailsVO details);

    /** 按编号分页返回当前申请人的申请。 */
    List<MallApplicationEntity> applicantList(MallApplicationActorVO applicant, long afterId, int limit);

    /** 仅查询当前申请人名下的指定申请。 */
    MallApplicationEntity applicantDetail(MallApplicationActorVO applicant, long id);

    /** 补交已驳回的申请，沿用原申请编号。 */
    MallApplicationEntity resubmit(MallApplicationActorVO applicant, long id, long version, MallApplicationDetailsVO details);

    /** 运营按状态和申请编号分页查看。 */
    List<MallApplicationEntity> opsList(SessionIdentityVO actor, String status, long afterId, int limit);

    /** 查询运营人员有权查看的指定申请。 */
    MallApplicationEntity opsDetail(SessionIdentityVO actor, long id);

    /** 审核通过并登记启用商城，重试沿用原申请。 */
    MallApplicationEntity approve(SessionIdentityVO actor, long id, long version);

    /** 驳回申请并保存此次审核原因。 */
    MallApplicationEntity reject(SessionIdentityVO actor, long id, long version, String reason);

}
