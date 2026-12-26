package groupbuy.market.plus.domain.trade.adapter.port;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/** 查询商城用户的账号和人群资格资料。 */
public interface CustomerProfilePort {
    /** 仅用于受保护的联调查询，原始资料不得出现在联调 HTTP 响应中。 */
    ProfileInspection inspect(String mallId,String userId);
    record ProfileInspection(Integer httpStatus,String code,Optional<CustomerProfile> profile) {
        @Override public String toString() { return "ProfileInspection[protected]"; }
    }


    /** 按认证商城及商城用户编号查询账号创建时间和该商城已完成订单总数。 */
    Optional<CustomerProfile> findByMallIdAndUserId(String mallId, String userId);

    /** 历史无商城归属流程沿用原有用户资料查询。 */
    Optional<CustomerProfile> findByUserId(String userId);

    /** 字段为空表示资料不可确认，空标签集合表示商城确认没有适用标签。 */
    record CustomerProfile(Instant accountCreatedAt, Long completedOrderCount, Set<String> audienceTagIds) {
        public CustomerProfile {
            if (audienceTagIds != null) {
                audienceTagIds = Set.copyOf(audienceTagIds);
            }
        }

        /** 构造只有老带新字段的存量资料。 */
        public CustomerProfile(Instant accountCreatedAt, long completedOrderCount) {
            this(accountCreatedAt, completedOrderCount, null);
        }
    }
}
