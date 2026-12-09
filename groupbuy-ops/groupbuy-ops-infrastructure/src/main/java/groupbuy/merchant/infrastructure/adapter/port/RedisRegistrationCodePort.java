package groupbuy.merchant.infrastructure.adapter.port;

import groupbuy.merchant.domain.account.model.valobj.VerificationPurpose;
import groupbuy.merchant.domain.account.adapter.port.RegistrationCodePort;
import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;
import groupbuy.merchant.infrastructure.redis.RegistrationCodeStore;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.client.RedisException;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** 将注册邮箱的并发和验证码保护交给 Redis 实现。 */
@Slf4j
@Component
public class RedisRegistrationCodePort implements RegistrationCodePort {

    @Resource
    private RegistrationCodeStore store;

    @Override
    public <T> T withEmailLock(VerificationPurpose purpose, String email, Supplier<T> action) {
        RLock lock = store.emailLock(purpose, email);
        try {
            if (!lock.tryLock(3, TimeUnit.SECONDS)) {
                throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
        } catch (RedisException failure) {
            log.warn("邮箱注册操作无法取得 Redis 锁，异常类型={}", failure.getClass().getSimpleName());
            throw new MerchantException(MerchantError.AUTH_UNAVAILABLE);
        }
        try {
            return action.get();
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RedisException | IllegalMonitorStateException failure) {
                // 释放失败交由看门狗租期处理，保留账号写入及会话签发的原始结果。
                log.warn("邮箱注册操作释放 Redis 锁失败，异常类型={}", failure.getClass().getSimpleName());
            }
        }
    }

    @Override
    public boolean allowSendFromIp(String clientIp) {
        return store.allowSendFromIp(clientIp);
    }

    @Override
    public boolean allowWelcomeResend(String email) {
        return store.allowWelcomeResend(email);
    }

    @Override
    public boolean replaceIfCooledDown(VerificationPurpose purpose, String email, RegistrationCode code) {
        return store.replaceIfCooledDown(purpose, email, code);
    }

    @Override
    public Optional<RegistrationCode> current(VerificationPurpose purpose, String email) {
        return store.current(purpose, email);
    }

    @Override
    public void recordMismatch(VerificationPurpose purpose, String email, String version) {
        store.recordMismatch(purpose, email, version);
    }

    @Override
    public void consume(VerificationPurpose purpose, String email, String version) {
        store.deleteVersion(purpose, email, version, false);
    }

    @Override
    public void discardFailedDelivery(VerificationPurpose purpose, String email, String version) {
        store.deleteVersion(purpose, email, version, true);
    }
}
