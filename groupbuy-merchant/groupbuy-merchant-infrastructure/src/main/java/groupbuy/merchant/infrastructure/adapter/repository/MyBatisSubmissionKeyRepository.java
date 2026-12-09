package groupbuy.merchant.infrastructure.adapter.repository;

import groupbuy.merchant.domain.onboarding.adapter.repository.SubmissionKeyRepository;
import groupbuy.merchant.infrastructure.dao.SubmissionKeyDao;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/** 保存商家后端生成的幂等键，使网络超时后的提交可重放。 */
@Repository
public class MyBatisSubmissionKeyRepository implements SubmissionKeyRepository {

    @Resource
    private SubmissionKeyDao dao;

    /** 原子插入后读取已保存的键，并发首次提交共享同一个键。 */
    @Override
    public String getOrCreate(long applicantId, UUID submissionId) {
        String request = submissionId.toString();
        dao.insertIfAbsent(applicantId, request, UUID.randomUUID().toString());
        String key = dao.find(applicantId, request);
        if (key == null) {
            throw new IllegalStateException("未能持久化商城申请提交标识");
        }
        return key;
    }
}
