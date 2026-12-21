package groupbuy.ops.domain.account.merchant.adapter.port;

/** 管理密码哈希，原始密码仅用于校验或生成摘要。 */
public interface IMerchantPasswordPort {
    String hash(String password);

    /** 账号不存在时也执行等价哈希验证以统一登录响应耗时。 */
    boolean matches(String password, String passwordHash);
}
