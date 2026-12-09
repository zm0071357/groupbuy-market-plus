package groupbuy.ops.domain.account.service;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Locale;

/** 为商城开发者生成保留前导零的 8 位随机登录名。 */
@MerchantFeatureComponent
@Component
public class MerchantUsernameGenerator {
    private final SecureRandom random = new SecureRandom();

    /** 生成一个候选值，最终唯一性由持久化层保证。 */
    public String next() {
        return String.format(Locale.ROOT, "%08d", random.nextInt(100_000_000));
    }
}
