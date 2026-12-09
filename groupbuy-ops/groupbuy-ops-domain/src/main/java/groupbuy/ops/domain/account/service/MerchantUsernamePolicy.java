package groupbuy.ops.domain.account.service;

import groupbuy.ops.types.MerchantErrorCodeEnum;
import groupbuy.ops.types.MerchantException;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/** 商城开发者全局用户名的分配规则。 */
@MerchantFeatureComponent
@Component
public class MerchantUsernamePolicy {

    private static final int MAX_USERNAME_ATTEMPTS = 32;

    @Resource
    private MerchantUsernameGenerator candidates;

    /** 在注册事务内尝试候选用户名，冲突耗尽时按认证服务不可用处理。 */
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
