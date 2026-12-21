package groupbuy.ops.domain.shopsso;

import java.util.Optional;

/** 从核心读取已启用商城的当前展示名称。 */
public interface ShopSsoMallPort {
    Optional<String> findEnabledName(String mallId);
}
