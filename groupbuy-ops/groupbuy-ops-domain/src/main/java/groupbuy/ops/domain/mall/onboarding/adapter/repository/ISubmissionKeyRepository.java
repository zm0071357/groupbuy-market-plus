package groupbuy.ops.domain.mall.onboarding.adapter.repository;

import java.util.UUID;

/** 持久化首次提交使用的运营幂等键。 */
public interface ISubmissionKeyRepository {

    /** 按申请人和本次提交标识返回稳定的后端幂等键。 */
    String getOrCreate(long applicantId, UUID submissionId);

    /** 核对历史申请的幂等键确由指定开发者生成。 */
    boolean hasKey(long applicantId, String key);
}
