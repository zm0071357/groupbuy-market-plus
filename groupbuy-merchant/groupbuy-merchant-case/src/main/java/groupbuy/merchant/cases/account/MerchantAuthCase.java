package groupbuy.merchant.cases.account;

import groupbuy.merchant.domain.account.adapter.port.MerchantSessionPort;
import groupbuy.merchant.domain.account.adapter.port.PasswordPort;
import groupbuy.merchant.domain.account.adapter.port.RegistrationCodePort;
import groupbuy.merchant.domain.account.adapter.port.RegistrationMailPort;
import groupbuy.merchant.domain.account.adapter.port.VerificationDigestPort;
import groupbuy.merchant.domain.account.adapter.repository.MerchantAccountRepository;
import groupbuy.merchant.domain.account.model.entity.MerchantAccountEntity;
import groupbuy.merchant.domain.account.model.valobj.MerchantIdentity;
import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;
import groupbuy.merchant.domain.account.service.AccountPolicy;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/** 编排邮箱注册、密码登录及商家会话的生命周期。 */
@Service
public class MerchantAuthCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(MerchantAuthCase.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Resource
    private MerchantAccountRepository accounts;
    @Resource
    private RegistrationCodePort codes;
    @Resource
    private RegistrationMailPort mail;
    @Resource
    private VerificationDigestPort digests;
    @Resource
    private PasswordPort passwords;
    @Resource
    private MerchantSessionPort sessions;
    @Resource(name = "merchantRegistrationMailExecutor")
    private Executor mailExecutor;

    @Value("${groupbuy.merchant.registration.validity-minutes:15}")
    private int validityMinutes;
    @Value("${groupbuy.merchant.registration.cooldown-seconds:60}")
    private int cooldownSeconds;

    /** 受理发码请求，按统一提示返回页面倒计时所需秒数。 */
    public int sendRegistrationCode(String emailInput, String clientIp) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        if (!codes.allowSendFromIp(clientIp)) {
            return cooldownSeconds;
        }

        return codes.withEmailLock(email, () -> {
            if (accounts.findByEmail(email).isPresent()) {
                return cooldownSeconds;
            }

            String plaintext = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
            RegistrationCode code = digests.create(email, plaintext);
            if (codes.replaceIfCooledDown(email, code)) {
                enqueueDelivery(email, plaintext, code.version());
            }
            return cooldownSeconds;
        });
    }

    /** 创建商城开发者账号，数据库提交后消费验证码并建立会话。 */
    public AuthSession register(String emailInput, String verificationCode, String password) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        AccountPolicy.validateRegistrationPassword(password);
        AccountPolicy.validateVerificationCode(verificationCode);

        return codes.withEmailLock(email, () -> {
            // 先核实验证码归属，再返回是否已有账号，避免通过注册探测邮箱。
            RegistrationCode code = codes.current(email)
                    .orElseThrow(() -> new MerchantException(MerchantError.INVALID_VERIFICATION_CODE));
            if (!digests.matches(email, verificationCode, code)) {
                codes.recordMismatch(email, code.version());
                throw new MerchantException(MerchantError.INVALID_VERIFICATION_CODE);
            }
            if (accounts.findByEmail(email).isPresent()) {
                throw new MerchantException(MerchantError.ACCOUNT_EXISTS);
            }

            MerchantAccountEntity account = accounts.registerMallDeveloper(email, passwords.hash(password));
            try {
                codes.consume(email, code.version());
                return openSession(account);
            } catch (RuntimeException failure) {
                LOGGER.warn("商家账号已创建，建立登录态失败，账号ID={}，异常类型={}",
                        account.id(), failure.getClass().getSimpleName());
                throw new MerchantException(MerchantError.ACCOUNT_CREATED);
            }
        });
    }

    /** 校验邮箱密码和账号状态，签发独立商家会话。 */
    public AuthSession login(String emailInput, String password) {
        String email = AccountPolicy.normalizeEmail(emailInput);
        if (!AccountPolicy.acceptsLoginPassword(password)) {
            throw new MerchantException(MerchantError.INVALID_CREDENTIALS);
        }
        MerchantAccountEntity account = accounts.findByEmail(email).orElse(null);
        boolean matches = passwords.matches(password, account == null ? null : account.passwordHash());
        if (!matches || account == null || !account.enabled()) {
            throw new MerchantException(MerchantError.INVALID_CREDENTIALS);
        }
        return openSession(account);
    }

    /** 校验会话并读取当前账号，失效或停用账号无法继续访问。 */
    public MerchantIdentity current(String token) {
        long accountId = sessions.accountId(token)
                .orElseThrow(() -> new MerchantException(MerchantError.UNAUTHENTICATED));
        return accounts.findById(accountId).filter(MerchantAccountEntity::enabled).map(MerchantAccountEntity::identity)
                .orElseThrow(() -> new MerchantException(MerchantError.UNAUTHENTICATED));
    }

    /** 撤销本次登录凭证。 */
    public void logout(String token) {
        sessions.revoke(token);
    }

    private AuthSession openSession(MerchantAccountEntity account) {
        return new AuthSession(sessions.issue(account.id()), account.identity());
    }

    private void enqueueDelivery(String email, String plaintext, String version) {
        try {
            mailExecutor.execute(() -> {
                try {
                    mail.send(email, plaintext, validityMinutes);
                } catch (RuntimeException failure) {
                    LOGGER.warn("注册邮件发送失败，异常类型={}", failure.getClass().getSimpleName());
                    discardDelivery(email, version);
                }
            });
        } catch (RejectedExecutionException failure) {
            discardDelivery(email, version);
            throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
        }
    }

    private void discardDelivery(String email, String version) {
        try {
            codes.discardFailedDelivery(email, version);
        } catch (RuntimeException failure) {
            LOGGER.warn("注册邮件失败后清理验证码失败，异常类型={}", failure.getClass().getSimpleName());
        }
    }

    /** 登录成功时生成的凭证与账号身份。 */
    public record AuthSession(String token, MerchantIdentity identity) {
        @Override
        public String toString() {
            return "AuthSession[accountId=" + identity.accountId() + "]";
        }
    }
}
