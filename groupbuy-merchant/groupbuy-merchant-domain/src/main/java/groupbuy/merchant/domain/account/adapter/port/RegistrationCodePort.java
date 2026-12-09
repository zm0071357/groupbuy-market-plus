package groupbuy.merchant.domain.account.adapter.port;

import groupbuy.merchant.domain.account.model.valobj.RegistrationCode;

import java.util.Optional;
import java.util.function.Supplier;

/** 管理注册发信限额、验证码生命周期与同一邮箱的并发操作。 */
public interface RegistrationCodePort {

    /** 同一规范化邮箱的发码及注册写入串行至操作完成。 */
    <T> T withEmailLock(String email, Supplier<T> action);

    boolean allowSendFromIp(String clientIp);

    /** 无冷却限制时保存新验证码及独立冷却记录。 */
    boolean replaceIfCooledDown(String email, RegistrationCode code);

    /** 查询有效的当前版本。 */
    Optional<RegistrationCode> current(String email);

    /** 累加当前版本的输错次数，达到上限后令其失效。 */
    void recordMismatch(String email, String version);

    /** 注册写入提交后消费同一版本。 */
    void consume(String email, String version);

    /** 发信失败后清理同一版本及其冷却，保留邮箱和 IP 发信频率限制。 */
    void discardFailedDelivery(String email, String version);
}
