package groupbuy.ops.cases.identity.impl;

import groupbuy.ops.cases.identity.IPlatformAuthCase;

import groupbuy.merchant.cases.account.IEmailVerificationCase;
import groupbuy.merchant.cases.account.IMerchantAuthCase;
import groupbuy.merchant.domain.account.model.valobj.VerificationPurpose;
import groupbuy.merchant.domain.account.service.AccountPolicy;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import groupbuy.ops.cases.system.IOpsSystemCase;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity.AccountType;
import groupbuy.ops.domain.identity.adapter.repository.PlatformLoginRepository;
import groupbuy.ops.domain.system.model.valobj.SessionIdentity;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.function.Supplier;

/** 定位全平台登录账号，并签发该账号所属工作区的会话。 */
@Service
public class PlatformAuthCaseImpl implements IPlatformAuthCase {

    @Resource
    private PlatformLoginRepository identities;
    @Resource
    private IOpsSystemCase operators;
    @Resource
    private ObjectProvider<IMerchantAuthCase> merchants;
    @Resource
    private ObjectProvider<IEmailVerificationCase> mail;

    /** 统一账号密码入口，运营账号继续使用原有身份校验与审计。 */
    @Override
    public Login login(String usernameInput, String password) {
        String username = usernameInput.strip().toLowerCase(Locale.ROOT);
        PlatformLoginIdentity identity = identities.findByUsername(username).orElse(null);
        if (identity == null || identity.accountType() == AccountType.OPERATOR) {
            return operatorLogin(() -> operators.login(username, password));
        }
        var merchant = merchants.getIfAvailable();
        if (merchant == null) {
            throw new MerchantException(MerchantError.INVALID_CREDENTIALS, "用户名或密码错误");
        }
        try {
            return merchantLogin(merchant.loginByUsername(identity.accountId(), password), identity.verifiedEmail());
        } catch (MerchantException failure) {
            if (failure.getError() == MerchantError.INVALID_CREDENTIALS) {
                throw new MerchantException(MerchantError.INVALID_CREDENTIALS, "用户名或密码错误");
            }
            throw failure;
        }
    }

    /** 向已验证邮箱发送一次性登录验证码。 */
    @Override
    public int sendLoginCode(String emailInput, String clientIp) {
        IEmailVerificationCase verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        return verification.send(VerificationPurpose.LOGIN, email, "", clientIp,
                () -> identities.findByEmail(email).isPresent());
    }

    /** 消费一次性登录验证码后按已验证邮箱归属签发会话。 */
    @Override
    public Login loginByEmail(String emailInput, String plaintext) {
        IEmailVerificationCase verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        return verification.withVerifiedCode(VerificationPurpose.LOGIN, email, "", plaintext, code -> {
            verification.consume(VerificationPurpose.LOGIN, email, code);
            PlatformLoginIdentity identity = identities.findByEmail(email)
                    .orElseThrow(() -> new MerchantException(MerchantError.INVALID_VERIFICATION_CODE));
            return switch (identity.accountType()) {
                case OPERATOR -> operatorLogin(() -> operators.loginWithVerifiedEmail(identity.accountId()));
                case MERCHANT -> merchantLogin(merchants.getObject().loginWithVerifiedEmail(identity.accountId()), email);
            };
        });
    }

    /** 为当前运营会话申请用于首次绑定的验证码。 */
    @Override
    public int sendOperatorBindingCode(SessionIdentity actor, String emailInput, String clientIp) {
        IEmailVerificationCase verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        return verification.send(VerificationPurpose.OPERATOR_BINDING, email, scope(actor), clientIp,
                () -> identities.findByEmail(email).isEmpty() && operatorEmail(actor.id()) == null);
    }

    /** 确认验证码归属后将邮箱与当前操作员绑定。 */
    @Override
    public void bindOperatorEmail(SessionIdentity actor, String emailInput, String plaintext) {
        IEmailVerificationCase verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        verification.withVerifiedCode(VerificationPurpose.OPERATOR_BINDING, email, scope(actor), plaintext, code -> {
            if (!identities.bindOperatorEmail(actor.id(), actor.authVersion(), email)
                    && !email.equals(operatorEmail(actor.id()))) {
                throw new MerchantException(MerchantError.ACCOUNT_EXISTS, "该邮箱已绑定或当前账号已绑定邮箱");
            }
            verification.consume(VerificationPurpose.OPERATOR_BINDING, email, code);
            return null;
        });
    }

    /** 返回在当前账号上确认过的邮箱。 */
    private String operatorEmail(long operatorId) {
        return identities.findByAccount(AccountType.OPERATOR, operatorId)
                .map(PlatformLoginIdentity::verifiedEmail).orElse(null);
    }

    private IEmailVerificationCase requireEmailVerification() {
        IEmailVerificationCase verification = mail.getIfAvailable();
        if (verification == null) {
            throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
        }
        return verification;
    }

    private Login operatorLogin(Supplier<IOpsSystemCase.Login> authenticate) {
        try {
            var login = authenticate.get();
            return new Login(AccountType.OPERATOR, login.token(), login.user().username(), login.verifiedEmail());
        } catch (OpsException failure) {
            if (failure.getError() == OpsError.UNAUTHENTICATED) {
                throw new MerchantException(MerchantError.INVALID_CREDENTIALS, "用户名或密码错误");
            }
            throw failure;
        }
    }

    private static Login merchantLogin(IMerchantAuthCase.AuthSession login, String verifiedEmail) {
        return new Login(AccountType.MERCHANT, login.token(), login.identity().username(), verifiedEmail);
    }

    private static String scope(SessionIdentity actor) {
        return actor.id() + ":" + actor.authVersion();
    }
}
