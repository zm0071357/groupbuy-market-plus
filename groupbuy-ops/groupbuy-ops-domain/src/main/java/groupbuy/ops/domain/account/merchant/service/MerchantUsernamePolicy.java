package groupbuy.ops.domain.account.merchant.service;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/** 外部账号全局用户名的分配规则。 */
@Component
public class MerchantUsernamePolicy {

    private static final int MAX_USERNAME_ATTEMPTS = 32;

    @Resource
    private MerchantUsernameGenerator candidates;

    /** 在开户或注册事务内尝试候选用户名，冲突耗尽时按认证服务不可用处理。 */
    public String reserve(Predicate<String> tryReserve) {
        for (int attempt = 0; attempt < MAX_USERNAME_ATTEMPTS; attempt++) {
            String username = candidates.next();
            if (tryReserve.test(username)) {
                return username;
            }
        }
        throw new MerchantException(MerchantErrorCodeEnum.AUTH_UNAVAILABLE);
    }
}
