package groupbuy.market.plus.domain.trade.adapter.port;

import java.time.Instant;
import java.util.Optional;

/** 查询商城用户用于判定老带新资格的账号信息。 */
public interface CustomerProfilePort {

    /** 按平台用户查询账号创建时间和全平台已完成订单总数，无法确认时返回空。 */
    Optional<CustomerProfile> findByUserId(String userId);

    /** 已完成订单总数为非负整数，账号创建时间使用绝对时间。 */
    record CustomerProfile(Instant accountCreatedAt, long completedOrderCount) {}
}
