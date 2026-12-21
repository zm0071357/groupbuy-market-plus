package groupbuy.ops.domain.account.ops.model.valobj;

import java.time.Instant;

/** 登录与系统操作的审计记录。actorId 为 0 时表示未知账号或初始化任务。 */
public record AuditEntryVO(long id, long actorId, String action, String target, String outcome, Instant createdAt) {
}
