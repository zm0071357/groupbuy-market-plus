package groupbuy.ops.domain.account.merchant.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Locale;

/** 为外部账号生成保留前导零的 8 位随机登录名。 */
@Component
public class MerchantUsernameGenerator {
    private final SecureRandom random = new SecureRandom();

    /** 生成一个候选值，最终唯一性由持久化层保证。 */
    public String next() {
        return String.format(Locale.ROOT, "%08d", random.nextInt(100_000_000));
    }
}
