package groupbuy.merchant.domain.onboarding.adapter.repository;

import java.util.UUID;

/** 持久化首次提交使用的运营幂等键。 */
public interface SubmissionKeyRepository {

    /** 按申请人和本次提交标识返回稳定的后端幂等键。 */
    String getOrCreate(long applicantId, UUID submissionId);
}
