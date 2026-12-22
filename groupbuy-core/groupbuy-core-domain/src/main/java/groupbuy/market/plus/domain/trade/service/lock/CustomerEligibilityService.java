package groupbuy.market.plus.domain.trade.service.lock;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** 使用平台账号创建时间和已完成订单总数判定老带新资格。 */
@Service
public class CustomerEligibilityService {

    private static final Duration NEW_CUSTOMER_PERIOD = Duration.ofDays(7);
    private static final int NEW_CUSTOMER_MAX_COMPLETED_ORDERS = 3;

    @Resource
    private CustomerProfilePort customerProfilePort;

    private Clock clock = Clock.systemUTC();

    /** 新老客资格及两种操作各自的拒绝原因。 */
    public enum Qualification {
        NEW(ResponseCodeEnum.E0047, null),
        RETURNING(null, ResponseCodeEnum.E0048),
        UNAVAILABLE(ResponseCodeEnum.E0049, ResponseCodeEnum.E0049);

        private final ResponseCodeEnum openRejection;
        private final ResponseCodeEnum joinRejection;

        Qualification(ResponseCodeEnum openRejection, ResponseCodeEnum joinRejection) {
            this.openRejection = openRejection;
            this.joinRejection = joinRejection;
        }

        /** 未通过时返回对应业务响应码。 */
        public ResponseCodeEnum rejection(boolean joining) {
            return joining ? joinRejection : openRejection;
        }
    }

    /** 注册未满七天且已完成订单不超过三单的用户为新客。 */
    public Qualification qualify(ActivityOwnerVO owner, String userId) {
        var result = owner == null || owner.isLegacy()
                ? customerProfilePort.findByUserId(userId)
                : customerProfilePort.findByMallIdAndUserId(owner.getMallId(), userId);
        CustomerProfilePort.CustomerProfile profile = result.orElse(null);
        Instant now = clock.instant();
        if (profile == null || profile.accountCreatedAt() == null || profile.accountCreatedAt().isAfter(now)
                || profile.completedOrderCount() < 0) {
            return Qualification.UNAVAILABLE;
        }
        boolean registeredWithinSevenDays = profile.accountCreatedAt().isAfter(now.minus(NEW_CUSTOMER_PERIOD));
        return registeredWithinSevenDays && profile.completedOrderCount() <= NEW_CUSTOMER_MAX_COMPLETED_ORDERS
                ? Qualification.NEW : Qualification.RETURNING;
    }
}
