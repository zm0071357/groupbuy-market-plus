package groupbuy.market.plus.domain.trade.adapter.port;

import java.time.Instant;
import java.util.Optional;

/** 查询商城用户用于判定老带新资格的账号信息。 */
public interface CustomerProfilePort {

    /** 按认证商城及商城用户编号查询账号创建时间和该商城已完成订单总数。 */
    Optional<CustomerProfile> findByMallIdAndUserId(String mallId, String userId);

    /** 历史无商城归属流程沿用原有用户资料查询。 */
    Optional<CustomerProfile> findByUserId(String userId);

    /** 已完成订单总数为非负整数，账号创建时间使用绝对时间。 */
    record CustomerProfile(Instant accountCreatedAt, long completedOrderCount) {}
}
