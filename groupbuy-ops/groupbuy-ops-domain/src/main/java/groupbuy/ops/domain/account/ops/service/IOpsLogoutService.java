package groupbuy.ops.domain.account.ops.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 定义运营会话撤销、审计和退出任务维护的领域操作。 */
public interface IOpsLogoutService {

    /** 请求退出并提交可重试任务，令牌已由入口会话校验。 */
    String requestLogout(long actorId, String token);

    /** 仅在任务仍待处理时撤销会话，并返回供排查和审计关联的操作员 ID。 */
    Optional<Long> revokePending(String taskId);

    /** 成功撤销会话后，完成任务并记录退出审计。 */
    void recordCompletion(String taskId);

    /** 查询当前时间已到期的退出任务标识。 */
    List<String> findDueTaskIds(Instant now, int limit);

    /** 将仍待执行的任务延期，避免故障任务持续占满扫描批次。 */
    void postpone(String taskId, Instant nextAttemptAt);

    /** 清除已完成且超过保留窗口的退出任务。 */
    void deleteCompletedBefore(Instant cutoff, int limit);
}
