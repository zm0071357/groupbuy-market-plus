package groupbuy.ops.domain.mall.onboarding.adapter.repository;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.domain.mall.onboarding.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** 商城入驻申请读写及审核历史的持久化契约。 */
public interface IMallApplicationRepository {
    /** 按申请编号查询。申请人查询时同时限制归属，更新时锁定至事务提交。 */
    Optional<MallApplicationEntity> find(long id, MallApplicationActorVO applicant, boolean lock);

    /** 开启写事务并锁定申请，执行状态变更与本地写入后统一提交。 */
    <T> T withLockedApplication(long id, MallApplicationActorVO applicant, Function<MallApplicationEntity, T> operation);

    /** 按申请人与首次提交幂等键查找历史申请。 */
    Optional<MallApplicationEntity> findSubmission(MallApplicationActorVO applicant, String submissionKey);

    /** 按编号升序分页，支持申请人范围和运营状态筛选。 */
    List<MallApplicationEntity> list(MallApplicationActorVO applicant, MallApplicationStatusEnum status, long afterId, int limit);

    /** 插入首次提交。若同一提交已存在，返回 false。 */
    boolean insert(MallApplicationEntity application);

    /** 按读取时的版本及申请归属更新，失败表示申请已被并发修改。 */
    void update(MallApplicationEntity application, long expectedVersion);

    /** 原子保存审核状态、审核历史和运营审计。 */
    void saveReview(MallApplicationEntity application, long expectedVersion, long actorId, String action);

    /** 保存该申请的运营审计，可与申请状态写入共同提交。 */
    void appendAudit(long id, long actorId, String action, String outcome);
}
