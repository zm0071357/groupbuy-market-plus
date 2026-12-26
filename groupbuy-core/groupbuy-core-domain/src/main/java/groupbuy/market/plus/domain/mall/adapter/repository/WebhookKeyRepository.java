package groupbuy.market.plus.domain.mall.adapter.repository;

/** 外部商城签名密钥管理，写入须与审计记录同时提交。 */
public interface WebhookKeyRepository {
    /** 仅返回可展示的版本信息，内部商城或未登记时返回空。 */
    Status status(String mallId);

    /** 保留当前签名，按预期操作版本替换待用密钥。 */
    void stage(String mallId, long accountId, int revision, byte[] key);

    /** 核对待用密钥可解密后，按预期版本切换。 */
    void activate(String mallId, long accountId, int revision);

    /** 每次投递读取生效密钥，仅未切换的商城使用部署配置。 */
    byte[] signingKey(String mallId);

    /** revision 是操作版本，存在待用密钥时亦为待用版本。 */
    record Status(int revision, Integer activeVersion, boolean pending, boolean legacy, boolean ready, java.time.Instant changedAt) {}
}
