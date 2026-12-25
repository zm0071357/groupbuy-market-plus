package groupbuy.ops.cases.account.identity;

import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;

/** 平台统一登录和运营账号邮箱绑定。 */
public interface IPlatformAuthCaseService {
    /** 用平台用户名和密码登录。 */
    Login login(String username, String password);

    /** 为已验证或等待首次激活的邮箱受理登录验证码。 */
    int sendLoginCode(String email, String clientIp);

    /** 校验邮箱登录验证码并签发会话。 */
    Login loginByEmail(String email, String code);

    /** 使用短期激活凭证完成首次密码设置。 */
    Login activate(String activationToken, String password);

    /** 为当前运营账号受理绑定验证码。 */
    int sendOperatorBindingCode(SessionIdentityVO actor, String email, String clientIp);

    /** 将已验证邮箱绑定到当前运营账号。 */
    void bindOperatorEmail(SessionIdentityVO actor, String email, String code);

    /** 登录结果标识会话所属账号空间。 */
    record Login(AccountTypeEnum accountType, String token, String username, String email,
                 String activationToken, String shopAccessToken) {
        public Login(AccountTypeEnum accountType, String token, String username, String email) {
            this(accountType, token, username, email, null, null);
        }

        @Override
        public String toString() {
            return "PlatformLogin[" + accountType + "]";
        }
    }
}
