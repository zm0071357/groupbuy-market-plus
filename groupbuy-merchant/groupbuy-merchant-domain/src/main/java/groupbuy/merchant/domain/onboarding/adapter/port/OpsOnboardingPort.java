package groupbuy.merchant.domain.onboarding.adapter.port;

import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationProgressVO;

import java.util.List;

/** 代表已认证的商城申请人向运营服务办理入驻。 */
public interface OpsOnboardingPort {

    /** 提交资料，按幂等键重放同一次申请。 */
    ApplicationProgressVO submit(long applicantId, String idempotencyKey, ApplicationDetailsVO details);

    /** 按申请编号升序读取本人申请。 */
    List<ApplicationProgressVO> list(long applicantId, long afterId, int limit);

    /** 查看本人申请的最新进度。 */
    ApplicationProgressVO detail(long applicantId, long id);

    /** 沿用原申请编号补交资料。 */
    ApplicationProgressVO resubmit(long applicantId, long id, long version, ApplicationDetailsVO details);

    /** 变更本人待开通申请的回调地址。 */
    ApplicationProgressVO updateCallback(long applicantId, long id, long version, String callbackUrl);
}
