package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationActorVO;
import groupbuy.ops.domain.mall.onboarding.model.valobj.MallApplicationStatusEnum;
import groupbuy.ops.infrastructure.dao.po.MallApplicationPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 声明商城申请及审核历史的 MyBatis 映射入口。 */
@Mapper
public interface IMallApplicationDao {
    /** 按申请编号查询，按需限定归属并锁定该行。 */
    MallApplicationPO find(@Param("id") long id, @Param("applicant") MallApplicationActorVO applicant, @Param("lock") boolean lock);

    /** 按归属与幂等键查询首次提交。 */
    MallApplicationPO findSubmission(@Param("applicant") MallApplicationActorVO applicant, @Param("submissionKey") String submissionKey);

    /** 按申请编号分页读取。 */
    List<MallApplicationPO> list(@Param("applicant") MallApplicationActorVO applicant, @Param("status") MallApplicationStatusEnum status,
                                 @Param("afterId") long afterId, @Param("limit") int limit);

    /** 写入首次申请。 */
    int insert(@Param("row") MallApplicationPO application);

    /** 按原版本更新申请。 */
    int update(@Param("row") MallApplicationPO application, @Param("expectedVersion") long expectedVersion);

    /** 追加一次审核决定与当时填写的驳回原因。 */
    int insertReview(@Param("id") long id, @Param("version") long version, @Param("reviewerId") long reviewerId,
                     @Param("decision") String decision, @Param("reason") String reason, @Param("reviewedAt") Instant reviewedAt);
}
