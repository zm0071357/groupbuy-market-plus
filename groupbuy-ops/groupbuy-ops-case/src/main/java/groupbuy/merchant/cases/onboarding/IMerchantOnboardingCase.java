package groupbuy.merchant.cases.onboarding;

import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;

import java.util.List;
import java.util.UUID;

/** 商城开发者办理本人入驻申请的用例。 */
public interface IMerchantOnboardingCase {
    /** 校验账号能否办理入驻，并返回可信申请人编号。 */
    long requireApplicant(MerchantIdentity identity);

    /** 按页面提交标识幂等创建申请。 */
    MallApplicationEntity submit(long applicantId, UUID submissionId, ApplicationDetailsVO details);

    /** 分页查看本人申请。 */
    List<MallApplicationEntity> list(long applicantId, long afterId, int limit);

    /** 查询本人申请详情。 */
    MallApplicationEntity detail(long applicantId, long id);

    /** 按当前版本沿用原编号补交。 */
    MallApplicationEntity resubmit(long applicantId, long id, long version, ApplicationDetailsVO details);

    /** 按当前版本修改待开通申请的回调地址。 */
    MallApplicationEntity updateCallback(long applicantId, long id, long version, String callbackUrl);
}
