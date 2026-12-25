package groupbuy.ops.cases.shop.onboarding;

import groupbuy.ops.domain.shop.onboarding.model.entity.ShopOnboardingApplicationEntity;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationDetailsVO;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;

import java.util.List;

/** 商城入驻提报和团一团运营审核的用例入口。 */
public interface IShopOnboardingCaseService {
    /** 创建商铺入驻申请，重复的首次提交返回原申请当前进度。 */
    ShopOnboardingApplicationEntity submit(String mallId, String key, String externalShopId, ShopApplicationDetailsVO details);

    /** 返回可信商城名下的指定商铺申请。 */
    ShopOnboardingApplicationEntity mallDetail(String mallId, long id);

    /** 商城补交自己名下的已驳回申请。 */
    ShopOnboardingApplicationEntity resubmit(String mallId, long id, long version, ShopApplicationDetailsVO details);

    /** 按编号和状态查询运营可见的商铺申请。 */
    List<ShopOnboardingApplicationEntity> opsList(SessionIdentityVO actor, String status, long afterId, int limit);

    /** 运营查看任一商城下的单条商铺申请。 */
    ShopOnboardingApplicationEntity opsDetail(SessionIdentityVO actor, long id);

    /** 运营审核通过后自动开户并登记通知任务。 */
    ShopOnboardingApplicationEntity approve(SessionIdentityVO actor, long id, long version);

    /** 运营驳回当前申请并登记商城通知任务。 */
    ShopOnboardingApplicationEntity reject(SessionIdentityVO actor, long id, long version, String reason);
}
