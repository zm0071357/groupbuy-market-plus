package groupbuy.ops.domain.mall.developer.adapter.repository;

/** 持久化商城凭证签发预留，使成员变更与签发互斥。 */
public interface IDeveloperMallCredentialIssuanceRepository {

    /** 在持有商城行锁的事务内拒绝与有效签发预留冲突的操作。 */
    void requireAvailable(String mallId);

    /** 在持有商城行锁的事务内记录当前签发尝试，替换此前已过期的预留。 */
    void reserve(String mallId, String attemptId);

    /** 仅当本次尝试仍有效时结束预留，返回是否成功结束。 */
    boolean finish(String mallId, String attemptId);
}
