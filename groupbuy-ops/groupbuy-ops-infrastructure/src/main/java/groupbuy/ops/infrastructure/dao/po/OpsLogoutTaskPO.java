package groupbuy.ops.infrastructure.dao.po;

/** 待执行的退出任务，令牌密文由仓储解封。 */
public record OpsLogoutTaskPO(long actorId, byte[] tokenCiphertext) {
}
