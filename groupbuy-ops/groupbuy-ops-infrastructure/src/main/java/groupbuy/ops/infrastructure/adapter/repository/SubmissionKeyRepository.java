package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.mall.onboarding.adapter.repository.ISubmissionKeyRepository;
import groupbuy.ops.infrastructure.dao.ISubmissionKeyDao;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/** 持久化商家首次提交的幂等键，确保跨版本和重试都使用同一个键。 */
@MerchantFeatureComponent
@Repository("myBatisSubmissionKeyRepository")
public class SubmissionKeyRepository implements ISubmissionKeyRepository {

    @Resource
    private ISubmissionKeyDao dao;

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
    @Override
    public boolean hasKey(long applicantId, String key) {
        return key != null && dao.hasKey(applicantId, key);
    }
}
