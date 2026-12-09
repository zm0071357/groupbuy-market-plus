package groupbuy.merchant.domain.account.model.entity;

import groupbuy.merchant.domain.account.model.valobj.AccountRole;
import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/** 商家平台账号，保持原邮箱与角色归属并持有平台用户名。 */
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PRIVATE, force = true)
@Accessors(fluent = true)
public final class MerchantAccountEntity {

    @Getter
    private final long id;
    private final String email;
    @Getter
    private final String passwordHash;
    private final AccountRole role;
    @Getter
    private final boolean enabled;
    private final String username;

    /** 构造参数中的密码摘要和邮箱不进入日志。 */
    public static class MerchantAccountEntityBuilder {
        @Override
        public String toString() {
            return "MerchantAccountEntityBuilder";
        }
    }

    /** 返回不携带密码哈希的账号身份。 */
    public MerchantIdentity identity() {
        return new MerchantIdentity(id, email, role, username);
    }
}
