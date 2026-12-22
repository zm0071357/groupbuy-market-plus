package groupbuy.ops.infrastructure.dao.po;

import java.time.Instant;

/** 商城玩法有效配置及最近一次操作的审计投影。 */
public record MallGameplayPO(int mask, Long actorId, Instant changedAt, String outcome) {}
