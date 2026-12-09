package groupbuy.ops.cases.identity;

import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity.AccountType;
import groupbuy.ops.domain.system.model.valobj.SessionIdentity;

/** 平台统一登录和运营账号邮箱绑定。 */
public interface IPlatformAuthCase {
    /** 用平台用户名和密码登录。 */
    Login login(String username, String password);

    /** 为已验证的邮箱受理登录验证码。 */
    int sendLoginCode(String email, String clientIp);

    /** 校验邮箱登录验证码并签发会话。 */
    Login loginByEmail(String email, String code);

    /** 为当前运营账号受理绑定验证码。 */
    int sendOperatorBindingCode(SessionIdentity actor, String email, String clientIp);

    /** 将已验证邮箱绑定到当前运营账号。 */
    void bindOperatorEmail(SessionIdentity actor, String email, String code);

    /** 登录结果标识会话所属账号空间。 */
    record Login(AccountType accountType, String token, String username, String email) {
        @Override
        public String toString() {
            return "PlatformLogin[" + accountType + "]";
        }
    }
}
