package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.account.model.valobj.VerificationPurposeEnum;
import groupbuy.ops.domain.account.adapter.port.IRegistrationCodePort;
import groupbuy.ops.domain.account.model.valobj.RegistrationCodeVO;
import groupbuy.ops.infrastructure.redis.RegistrationCodeStore;
import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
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
@MerchantFeatureComponent
@Component
public class RedisRegistrationCodePort implements IRegistrationCodePort {

    @Resource
    private RegistrationCodeStore store;

    @Override
    public <T> T withEmailLock(VerificationPurposeEnum purpose, String email, Supplier<T> action) {
        RLock lock = store.emailLock(purpose, email);
        try {
            if (!lock.tryLock(3, TimeUnit.SECONDS)) {
                throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
        } catch (RedisException failure) {
            log.warn("邮箱注册操作无法取得 Redis 锁，异常类型={}", failure.getClass().getSimpleName());
            throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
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
    public boolean replaceIfCooledDown(VerificationPurposeEnum purpose, String email, RegistrationCodeVO code) {
        return store.replaceIfCooledDown(purpose, email, code);
    }

    @Override
    public Optional<RegistrationCodeVO> current(VerificationPurposeEnum purpose, String email) {
        return store.current(purpose, email);
    }

    @Override
    public void recordMismatch(VerificationPurposeEnum purpose, String email, String version) {
        store.recordMismatch(purpose, email, version);
    }

    @Override
    public void consume(VerificationPurposeEnum purpose, String email, String version) {
        store.deleteVersion(purpose, email, version, false);
    }

    @Override
    public void discardFailedDelivery(VerificationPurposeEnum purpose, String email, String version) {
        store.deleteVersion(purpose, email, version, true);
    }
}
