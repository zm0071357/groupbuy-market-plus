package groupbuy.ops.cases.account.merchant.impl;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.cases.account.merchant.IEmailVerificationCaseService;

import groupbuy.ops.domain.account.merchant.adapter.port.IRegistrationCodePort;
import groupbuy.ops.domain.account.merchant.adapter.port.IRegistrationMailPort;
import groupbuy.ops.domain.account.merchant.adapter.port.IVerificationDigestPort;
import groupbuy.ops.domain.account.merchant.model.valobj.MerchantIdentityVO;
import groupbuy.ops.domain.account.merchant.model.valobj.RegistrationCodeVO;
import groupbuy.ops.domain.account.merchant.model.valobj.VerificationPurposeEnum;
import groupbuy.ops.domain.account.merchant.service.AccountPolicy;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** 编排带用途隔离的邮件验证码和注册成功通知。 */
@Slf4j
@MerchantFeatureComponent
@Service
public class EmailVerificationCaseService implements IEmailVerificationCaseService {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Resource
    private IRegistrationCodePort codes;
    @Resource
    private IRegistrationMailPort mail;
    @Resource
    private IVerificationDigestPort digests;
    @Resource(name = "merchantRegistrationMailExecutor")
    private Executor mailExecutor;

    @Value("${groupbuy.merchant.registration.validity-minutes:15}")
    private int validityMinutes;
    @Value("${groupbuy.merchant.registration.cooldown-seconds:60}")
    private int cooldownSeconds;

    /** 对没有资格的邮箱也返回相同倒计时，避免公开可登录账号。 */
    @Override
    public int send(VerificationPurposeEnum purpose, String email, String scope, String clientIp, BooleanSupplier eligible) {
        if (!codes.allowSendFromIp(clientIp)) {
            return cooldownSeconds;
        }
        return codes.withEmailLock(purpose, email, () -> {
            if (!eligible.getAsBoolean()) {
                return cooldownSeconds;
            }
            String plaintext = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
            RegistrationCodeVO code = digests.create(purpose, email, scope, plaintext);
            if (codes.replaceIfCooledDown(purpose, email, code)) {
                enqueueCode(purpose, email, plaintext, code.version());
            }
            return cooldownSeconds;
        });
    }

    /** 校验当前版本，业务动作在邮箱和用途对应的锁内完成。 */
    @Override
    public <T> T withVerifiedCode(VerificationPurposeEnum purpose, String email, String scope, String plaintext,
                                  Function<RegistrationCodeVO, T> action) {
        AccountPolicy.validateVerificationCode(plaintext);
        return codes.withEmailLock(purpose, email, () -> {
            RegistrationCodeVO code = codes.current(purpose, email)
                    .orElseThrow(() -> new MerchantException(MerchantErrorCodeEnum.INVALID_VERIFICATION_CODE));
            if (!digests.matches(purpose, email, scope, plaintext, code)) {
                codes.recordMismatch(purpose, email, code.version());
                throw new MerchantException(MerchantErrorCodeEnum.INVALID_VERIFICATION_CODE);
            }
            return action.apply(code);
        });
    }

    /** 消费已使用的验证码版本。 */
    @Override
    public void consume(VerificationPurposeEnum purpose, String email, RegistrationCodeVO code) {
        codes.consume(purpose, email, code.version());
    }

    /** 新账号提交后安排通知。重发复用原用户名并执行邮箱冷却限制。 */
    @Override
    public void welcome(MerchantIdentityVO identity, boolean resend) {
        if (resend && !codes.allowWelcomeResend(identity.email())) {
            return;
        }
        try {
            mailExecutor.execute(() -> {
                try {
                    mail.sendWelcome(identity.email(), identity.username());
                } catch (RuntimeException failure) {
                    log.warn("注册成功通知发送失败，账号ID={}，异常类型={}", identity.accountId(),
                            failure.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException failure) {
            log.warn("注册成功通知队列繁忙，账号ID={}", identity.accountId());
            if (resend) {
                throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
            }
        }
    }

    private void enqueueCode(VerificationPurposeEnum purpose, String email, String plaintext, String version) {
        try {
            mailExecutor.execute(() -> {
                try {
                    mail.send(purpose, email, plaintext, validityMinutes);
                } catch (RuntimeException failure) {
                    log.warn("邮箱验证码发送失败，用途={}，异常类型={}", purpose, failure.getClass().getSimpleName());
                    discardDelivery(purpose, email, version);
                }
            });
        } catch (RejectedExecutionException failure) {
            discardDelivery(purpose, email, version);
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
        }
    }

    private void discardDelivery(VerificationPurposeEnum purpose, String email, String version) {
        try {
            codes.discardFailedDelivery(purpose, email, version);
        } catch (RuntimeException failure) {
            log.warn("邮箱验证码发送失败后无法清理，用途={}，异常类型={}", purpose, failure.getClass().getSimpleName());
        }
    }
}
