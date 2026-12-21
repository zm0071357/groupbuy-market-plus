package groupbuy.ops.domain.account.ops.model.entity;

import lombok.Getter;

/** 仍需撤销会话或补记审计的退出任务。会话令牌只供撤销操作使用。 */
@Getter
public final class OpsLogoutTaskEntity {

    private final long actorId;
    private final String token;

    public OpsLogoutTaskEntity(long actorId, String token) {
        this.actorId = actorId;
        this.token = token;
    }
}
