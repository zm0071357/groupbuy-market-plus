package groupbuy.ops.domain.shop.onboarding.adapter.repository;

import groupbuy.ops.domain.shop.onboarding.model.entity.ShopOnboardingApplicationEntity;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationDetailsVO;
import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationStatusEnum;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** 查询商铺申请，并将申请变更及开户写入纳入同一事务。 */
public interface IShopApplicationRepository {
    /** 返回首次提交的不可变指纹与申请的当前版本。 */
    Optional<Submission> findSubmission(String mallId, String key);

    /** 建立首次申请。店铺或幂等键已登记时返回 false。 */
    boolean insert(String mallId, String externalShopId, String key, String fingerprint, ShopApplicationDetailsVO details);

    /** 查询申请，mallId 非空时按所属商城过滤。 */
    Optional<ShopOnboardingApplicationEntity> find(long id, String mallId);

    /** 按申请编号升序查找指定状态的下一页。 */
    List<ShopOnboardingApplicationEntity> list(ShopApplicationStatusEnum status, long afterId, int limit);

    /** 在本地事务内锁定申请并执行操作，直至全部关联写入提交。 */
    <T> T withLockedApplication(long id, String mallId, Function<ShopOnboardingApplicationEntity, T> operation);

    /** 按旧状态和版本写入商城补交的资料。 */
    void updateResubmitted(ShopOnboardingApplicationEntity application, long expectedVersion);

    /** 开立申请店铺的经营账号，返回平台生成的账号编号。 */
    long createShopAccount(ShopOnboardingApplicationEntity application);

    /** 保存审核结果、审核历史和运营审计。 */
    void saveReview(ShopOnboardingApplicationEntity application, long expectedVersion, long actorId);

    /** 幂等查找返回的首次提交信息。 */
    record Submission(String fingerprint, ShopOnboardingApplicationEntity application) {
    }
}
