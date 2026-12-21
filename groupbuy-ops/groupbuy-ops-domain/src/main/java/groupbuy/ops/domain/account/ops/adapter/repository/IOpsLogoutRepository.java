package groupbuy.ops.domain.account.ops.adapter.repository;

import groupbuy.ops.domain.account.ops.model.entity.OpsLogoutTaskEntity;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 运营会话退出任务的持久化契约。 */
public interface IOpsLogoutRepository {

    /** 在撤销会话前提交退出任务，同一令牌重复提交返回同一个任务标识。 */
    String enqueue(long actorId, String token, Instant nextAttemptAt);

    /** 加载退出任务，已完成或不存在时返回空。 */
    Optional<OpsLogoutTaskEntity> findPending(String taskId);

    /** 按计划重试时间及任务标识顺序加载有限批次。 */
    List<String> findDueTaskIds(Instant now, int limit);

    /** 原子写入成功审计、标记完成并清除任务的会话令牌。 */
    void complete(String taskId, String action, String outcome, Instant now);

    /** 推迟仍待执行任务的下次重试时间。 */
    void postpone(String taskId, Instant nextAttemptAt);

    /** 分批删除已过保留期的完成记录。 */
    void deleteCompletedBefore(Instant cutoff, int limit);
}
