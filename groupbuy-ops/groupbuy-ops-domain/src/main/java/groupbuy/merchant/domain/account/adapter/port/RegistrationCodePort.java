package groupbuy.merchant.domain.account.adapter.port;

import groupbuy.merchant.domain.account.model.valobj.VerificationPurpose;
import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;

import java.util.Optional;
import java.util.function.Supplier;

/** 管理邮箱发信限额、验证码生命周期和同一邮箱同一用途的并发操作。 */
public interface RegistrationCodePort {

    /** 同一规范化邮箱的发码及注册写入串行至操作完成。 */
    <T> T withEmailLock(VerificationPurpose purpose, String email, Supplier<T> action);

    boolean allowSendFromIp(String clientIp);

    /** 限制同一邮箱主动重发注册成功通知的频率。 */
    boolean allowWelcomeResend(String email);

    /** 无冷却限制时保存新验证码及独立冷却记录。 */
    boolean replaceIfCooledDown(VerificationPurpose purpose, String email, RegistrationCode code);

    /** 查询有效的当前版本。 */
    Optional<RegistrationCode> current(VerificationPurpose purpose, String email);

    /** 累加当前版本的输错次数，达到上限后令其失效。 */
    void recordMismatch(VerificationPurpose purpose, String email, String version);

    /** 注册写入提交后消费同一版本。 */
    void consume(VerificationPurpose purpose, String email, String version);

    /** 发信失败后清理同一版本及其冷却，保留邮箱和 IP 发信频率限制。 */
    void discardFailedDelivery(VerificationPurpose purpose, String email, String version);
}
