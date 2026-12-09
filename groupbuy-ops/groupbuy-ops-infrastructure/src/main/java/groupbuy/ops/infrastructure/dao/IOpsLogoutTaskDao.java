package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.OpsLogoutTaskPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 运营退出任务的 MyBatis 接口。 */
@Mapper
public interface IOpsLogoutTaskDao {

    /** 新增待执行任务，主键约束保证同一个会话只有一条记录。 */
    int insert(@Param("taskId") String taskId, @Param("actorId") long actorId,
               @Param("tokenCiphertext") byte[] tokenCiphertext, @Param("nextAttemptAt") Instant nextAttemptAt);

    /** 查询仍待处理的会话。 */
    OpsLogoutTaskPO findPending(@Param("taskId") String taskId);

    /** 以重试时间和任务标识排序读取一批可执行任务。 */
    List<String> findDueTaskIds(@Param("now") Instant now, @Param("limit") int limit);

    /** 锁定待执行记录，保证审计只写一次。 */
    Long lockPendingActor(@Param("taskId") String taskId);

    /** 完成任务并清除密文。 */
    int finish(@Param("taskId") String taskId, @Param("now") Instant now);

    /** 更新待执行任务的下一次扫描时间。 */
    int postpone(@Param("taskId") String taskId, @Param("nextAttemptAt") Instant nextAttemptAt);

    /** 批量查找超过保留期的完成标记。 */
    List<String> findCompletedBefore(@Param("cutoff") Instant cutoff, @Param("limit") int limit);

    /** 删除仍满足保留策略的完成标记。 */
    int deleteCompletedBefore(@Param("taskIds") List<String> taskIds, @Param("cutoff") Instant cutoff);
}
