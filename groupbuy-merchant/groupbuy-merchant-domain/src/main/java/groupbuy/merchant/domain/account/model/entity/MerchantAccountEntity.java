package groupbuy.merchant.domain.account.model.entity;

import groupbuy.merchant.domain.account.model.valobj.AccountRole;
import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;

/** 商家平台账号，邮箱为规范化后的登录标识。 */
public final class MerchantAccountEntity {

    private final long id;
    private final String email;
    private final String passwordHash;
    private final AccountRole role;
    private final boolean enabled;

    public MerchantAccountEntity(long id, String email, String passwordHash, AccountRole role, boolean enabled) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.enabled = enabled;
    }

    public long id() {
        return id;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public boolean enabled() {
        return enabled;
    }

    /** 返回不携带密码哈希的账号身份。 */
    public MerchantIdentity identity() {
        return new MerchantIdentity(id, email, role);
    }
}
