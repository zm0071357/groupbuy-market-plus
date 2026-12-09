package groupbuy.ops.cases.account.impl;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.account.IEmailVerificationCase;
import groupbuy.ops.cases.account.IMerchantAuthCase;
import groupbuy.ops.cases.account.IMerchantRegistrationCase;

import groupbuy.ops.domain.account.adapter.port.MerchantSessionPort;
import groupbuy.ops.domain.account.adapter.port.PasswordPort;
import groupbuy.ops.domain.account.adapter.repository.MerchantAccountRepository;
import groupbuy.ops.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.ops.domain.account.model.valobj.MerchantIdentity;
import groupbuy.ops.domain.account.model.valobj.VerificationPurpose;
import groupbuy.ops.domain.account.service.AccountPolicy;
import groupbuy.ops.types.MerchantError;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.domain.identity.model.valobj.PlatformLoginIdentity.AccountType;
import groupbuy.ops.domain.identity.adapter.repository.PlatformLoginRepository;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** 编排邮箱注册、密码认证及商家会话的生命周期。 */
@Slf4j
@MerchantFeatureComponent
@Service
public class MerchantAuthCaseImpl implements IMerchantAuthCase {

    @Resource
    private MerchantAccountRepository accounts;
    @Resource
    private IMerchantRegistrationCase registration;
    @Resource
    private PlatformLoginRepository identities;
    @Resource
    private IEmailVerificationCase verification;
    @Resource
    private PasswordPort passwords;
    @Resource
    private MerchantSessionPort sessions;

    /** 受理注册发码请求，按统一提示返回页面倒计时所需秒数。 */
    @Override
    public int sendRegistrationCode(String emailInput, String clientIp) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        return verification.send(VerificationPurpose.REGISTRATION, email, "", clientIp,
                () -> !emailTaken(email));
    }

    /** 创建商城开发者账号，数据库提交后安排发信、消费验证码并建立会话。 */
    @Override
    public AuthSession register(String emailInput, String verificationCode, String password) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        AccountPolicy.validateRegistrationPassword(password);
        return verification.withVerifiedCode(VerificationPurpose.REGISTRATION, email, "", verificationCode, code -> {
            // 先核实验证码归属，再告知已注册状态。
            if (emailTaken(email)) {
                throw new MerchantException(MerchantError.ACCOUNT_EXISTS);
            }
            MerchantAccountEntity account = registration.registerMallDeveloper(email, passwords.hash(password));
            verification.welcome(account.identity(), false);
            try {
                verification.consume(VerificationPurpose.REGISTRATION, email, code);
                return openSession(account);
            } catch (RuntimeException failure) {
                log.warn("商家账号已创建，建立登录态失败，账号ID={}，异常类型={}",
                        account.id(), failure.getClass().getSimpleName());
                throw new MerchantException(MerchantError.ACCOUNT_CREATED,
                        MerchantError.ACCOUNT_CREATED.getMessage(), account.identity().username());
            }
        });
    }

    /** 校验旧版邮箱密码并签发独立商家会话。 */
    @Override
    public AuthSession login(String emailInput, String password) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        return openSession(authenticate(accounts.findByEmail(email).orElse(null), password));
    }

    /** 使用统一入口定位的账号校验密码并签发独立商家会话。 */
    @Override
    public AuthSession loginByUsername(long accountId, String password) {
        return openSession(authenticate(accounts.findById(accountId).orElse(null), password));
    }

    /** 平台校验邮箱验证码后为该账号签发商家会话。 */
    @Override
    public AuthSession loginWithVerifiedEmail(long accountId) {
        return openSession(accounts.findById(accountId).filter(MerchantAccountEntity::enabled)
                .orElseThrow(() -> new MerchantException(MerchantError.INVALID_CREDENTIALS)));
    }

    /** 校验凭据后重发当前账号的注册成功通知。 */
    @Override
    public void resendRegistrationNotice(String emailInput, String password) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        MerchantIdentity identity = authenticate(accounts.findByEmail(email).orElse(null), password).identity();
        if (!identity.role().canApplyForMallOnboarding() || identity.username() == null
                || identities.findByEmail(email).filter(login -> login.accountType()
                        == AccountType.MERCHANT
                        && login.accountId() == identity.accountId()).isEmpty()) {
            throw new MerchantException(MerchantError.FORBIDDEN);
        }
        verification.welcome(identity, true);
    }

    /** 校验会话并读取当前账号，失效或停用账号无法继续访问。 */
    @Override
    public MerchantIdentity current(String token) {
        long accountId = sessions.accountId(token)
                .orElseThrow(() -> new MerchantException(MerchantError.UNAUTHENTICATED));
        return accounts.findById(accountId).filter(MerchantAccountEntity::enabled).map(MerchantAccountEntity::identity)
                .orElseThrow(() -> new MerchantException(MerchantError.UNAUTHENTICATED));
    }

    /** 撤销本次登录凭证。 */
    @Override
    public void logout(String token) {
        sessions.revoke(token);
    }

    private MerchantAccountEntity authenticate(MerchantAccountEntity account, String password) {
        if (!AccountPolicy.acceptsLoginPassword(password)) {
            throw new MerchantException(MerchantError.INVALID_CREDENTIALS);
        }
        boolean matches = passwords.matches(password, account == null ? null : account.passwordHash());
        if (!matches || account == null || !account.enabled()) {
            throw new MerchantException(MerchantError.INVALID_CREDENTIALS);
        }
        return account;
    }

    private boolean emailTaken(String email) {
        return identities.findByEmail(email).isPresent() || accounts.findByEmail(email).isPresent();
    }

    private AuthSession openSession(MerchantAccountEntity account) {
        return new AuthSession(sessions.issue(account.id()), account.identity());
    }
}
