package groupbuy.ops.domain.account.ops.adapter.port;

/** 本地账号的密码摘要与校验端口。 */
public interface IOpsPasswordHashPort {
    /** 将明文密码转换为带随机盐的单向摘要。 */
    String encode(String password);

    /** 校验明文与已存密码摘要是否匹配。 */
    boolean matches(String password, String passwordHash);
}
