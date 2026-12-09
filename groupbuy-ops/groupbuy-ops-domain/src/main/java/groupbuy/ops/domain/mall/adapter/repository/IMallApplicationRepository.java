package groupbuy.ops.domain.mall.adapter.repository;

import groupbuy.ops.domain.mall.model.entity.MallApplicationEntity;
import groupbuy.ops.domain.mall.model.valobj.MallApplicationStatusEnum;

import java.util.List;
import java.util.Optional;

/** 商城入驻申请读写及审核历史的持久化契约。 */
public interface IMallApplicationRepository {
    /** 按申请编号查询。申请人查询时同时限制归属，更新时锁定至事务提交。 */
    Optional<MallApplicationEntity> find(long id, String applicantId, boolean lock);

    /** 按申请人与首次提交幂等键查找历史申请。 */
    Optional<MallApplicationEntity> findSubmission(String applicantId, String submissionKey);

    /** 按编号升序分页，支持申请人范围和运营状态筛选。 */
    List<MallApplicationEntity> list(String applicantId, MallApplicationStatusEnum status, long afterId, int limit);

    /** 插入首次提交。若同一提交已存在，返回 false。 */
    boolean insert(MallApplicationEntity application);

    /** 按读取时的版本及申请归属更新，失败表示申请已被并发修改。 */
    void update(MallApplicationEntity application, long expectedVersion);

    /** 保存独立的审核历史，后续补交时保留被驳回的原因。 */
    void appendReview(MallApplicationEntity application, long reviewerId);
}
