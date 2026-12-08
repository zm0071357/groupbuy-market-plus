package groupbuy.ops.infrastructure.dao.po;

import java.time.Instant;

/** 运营审计日志数据行，时间来自数据库。 */
public record OpsAuditPO(long id, long actorId, String action, String target, String outcome, Instant createdAt) {
}
