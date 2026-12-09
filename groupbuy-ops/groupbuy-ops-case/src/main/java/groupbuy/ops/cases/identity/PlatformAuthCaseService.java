package groupbuy.ops.cases.identity;

import groupbuy.ops.cases.IPlatformAuthCaseService;

import groupbuy.ops.cases.IEmailVerificationCaseService;
import groupbuy.ops.cases.IMerchantAuthCaseService;
import groupbuy.ops.domain.account.model.valobj.VerificationPurposeEnum;
import groupbuy.ops.domain.account.service.AccountPolicy;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.cases.IOpsSystemCaseService;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;
import groupbuy.ops.domain.identity.adapter.repository.IPlatformLoginRepository;
import groupbuy.ops.domain.system.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.function.Supplier;

/** 定位全平台登录账号，并签发该账号所属工作区的会话。 */
@Service
public class PlatformAuthCaseService implements IPlatformAuthCaseService {

    @Resource
    private IPlatformLoginRepository identities;
    @Resource
    private IOpsSystemCaseService operators;
    @Resource
    private ObjectProvider<IMerchantAuthCaseService> merchants;
    @Resource
    private ObjectProvider<IEmailVerificationCaseService> mail;

    /** 统一账号密码入口，运营账号继续使用原有身份校验与审计。 */
    @Override
    public Login login(String usernameInput, String password) {
        String username = usernameInput.strip().toLowerCase(Locale.ROOT);
        PlatformLoginIdentityVO identity = identities.findByUsername(username).orElse(null);
        if (identity == null || identity.accountType() == AccountTypeEnum.OPERATOR) {
            return operatorLogin(() -> operators.login(username, password));
        }
        var merchant = merchants.getIfAvailable();
        if (merchant == null) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_CREDENTIALS, "用户名或密码错误");
        }
        try {
            return merchantLogin(merchant.loginByUsername(identity.accountId(), password), identity.verifiedEmail());
        } catch (MerchantException failure) {
            if (failure.getError() == MerchantErrorCodeEnum.INVALID_CREDENTIALS) {
                throw new MerchantException(MerchantErrorCodeEnum.INVALID_CREDENTIALS, "用户名或密码错误");
            }
            throw failure;
        }
    }

    /** 向已验证邮箱发送一次性登录验证码。 */
    @Override
    public int sendLoginCode(String emailInput, String clientIp) {
        IEmailVerificationCaseService verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        return verification.send(VerificationPurposeEnum.LOGIN, email, "", clientIp,
                () -> identities.findByEmail(email).isPresent());
    }

    /** 消费一次性登录验证码后按已验证邮箱归属签发会话。 */
    @Override
    public Login loginByEmail(String emailInput, String plaintext) {
        IEmailVerificationCaseService verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        return verification.withVerifiedCode(VerificationPurposeEnum.LOGIN, email, "", plaintext, code -> {
            verification.consume(VerificationPurposeEnum.LOGIN, email, code);
            PlatformLoginIdentityVO identity = identities.findByEmail(email)
                    .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.INVALID_VERIFICATION_CODE));
            return switch (identity.accountType()) {
                case OPERATOR -> operatorLogin(() -> operators.loginWithVerifiedEmail(identity.accountId()));
                case MERCHANT -> merchantLogin(merchants.getObject().loginWithVerifiedEmail(identity.accountId()), email);
            };
        });
    }

    /** 为当前运营会话申请用于首次绑定的验证码。 */
    @Override
    public int sendOperatorBindingCode(SessionIdentityVO actor, String emailInput, String clientIp) {
        IEmailVerificationCaseService verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        return verification.send(VerificationPurposeEnum.OPERATOR_BINDING, email, scope(actor), clientIp,
                () -> identities.findByEmail(email).isEmpty() && operatorEmail(actor.id()) == null);
    }

    /** 确认验证码归属后将邮箱与当前操作员绑定。 */
    @Override
    public void bindOperatorEmail(SessionIdentityVO actor, String emailInput, String plaintext) {
        IEmailVerificationCaseService verification = requireEmailVerification();
        String email = AccountPolicy.normalizeEmail(emailInput);
        verification.withVerifiedCode(VerificationPurposeEnum.OPERATOR_BINDING, email, scope(actor), plaintext, code -> {
            if (!identities.bindOperatorEmail(actor.id(), actor.authVersion(), email)
                    && !email.equals(operatorEmail(actor.id()))) {
                throw new MerchantException(MerchantErrorCodeEnum.ACCOUNT_EXISTS, "该邮箱已绑定或当前账号已绑定邮箱");
            }
            verification.consume(VerificationPurposeEnum.OPERATOR_BINDING, email, code);
            return null;
        });
    }

    /** 返回在当前账号上确认过的邮箱。 */
    private String operatorEmail(long operatorId) {
        return identities.findByAccount(AccountTypeEnum.OPERATOR, operatorId)
                .map(PlatformLoginIdentityVO::verifiedEmail).orElse(null);
    }

    private IEmailVerificationCaseService requireEmailVerification() {
        IEmailVerificationCaseService verification = mail.getIfAvailable();
        if (verification == null) {
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
        }
        return verification;
    }

    private Login operatorLogin(Supplier<IOpsSystemCaseService.Login> authenticate) {
        try {
            var login = authenticate.get();
            return new Login(AccountTypeEnum.OPERATOR, login.token(), login.user().username(), login.verifiedEmail());
        } catch (OpsException failure) {
            if (failure.getError() == OpsErrorCodeEnum.UNAUTHENTICATED) {
                throw new MerchantException(MerchantErrorCodeEnum.INVALID_CREDENTIALS, "用户名或密码错误");
            }
            throw failure;
        }
    }

    private static Login merchantLogin(IMerchantAuthCaseService.AuthSession login, String verifiedEmail) {
        return new Login(AccountTypeEnum.MERCHANT, login.token(), login.identity().username(), verifiedEmail);
    }

    private static String scope(SessionIdentityVO actor) {
        return actor.id() + ":" + actor.authVersion();
    }
}
