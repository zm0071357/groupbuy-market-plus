package groupbuy.market.plus.domain.trade.service.lock;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerRulePort;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** 使用平台账号创建时间和已完成订单总数判定老带新资格。 */
@Service
public class CustomerEligibilityService {

    @Resource
    private CustomerProfilePort customerProfilePort;

    @Resource
    private CustomerRulePort customerRulePort;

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

    /** 新团优先使用活动门槛，存量活动继续读取原商城配置。 */
    public CustomerRuleVO openingRule(ActivityOwnerVO owner, CustomerRuleVO activityRule) {
        if (activityRule != null) {
            return activityRule;
        }
        if (owner == null || owner.isLegacy()) {
            return CustomerRuleVO.DEFAULT;
        }
        return customerRulePort.findByMallId(owner.getMallId()).orElse(CustomerRuleVO.DEFAULT);
    }

    /** 查询一次实时用户资料，同一次业务判断可使用不同组队的门槛。 */
    public Assessment assess(ActivityOwnerVO owner, String userId) {
        var result = owner == null || owner.isLegacy()
                ? customerProfilePort.findByUserId(userId)
                : customerProfilePort.findByMallIdAndUserId(owner.getMallId(), userId);
        return new Assessment(result.orElse(null), clock.instant());
    }

    /** 单次请求的账号资料和统一判定时点，避免多个组队重复查询。 */
    public record Assessment(CustomerProfilePort.CustomerProfile profile, Instant now) {
        /** 用同一份商城响应匹配活动人群，空标签列表表示不限人群。 */
        public ResponseCodeEnum audienceRejection(List<String> requiredTagIds, String matchMode) {
            if (requiredTagIds.isEmpty()) {
                return null;
            }
            if (profile == null || profile.audienceTagIds() == null) {
                return ResponseCodeEnum.E0059;
            }
            var userTags = profile.audienceTagIds();
            boolean matched = switch (matchMode) {
                case "ANY" -> requiredTagIds.stream().anyMatch(userTags::contains);
                case "ALL" -> userTags.containsAll(requiredTagIds);
                default -> false;
            };
            return matched ? null : ResponseCodeEnum.E0058;
        }

        /** 注册时长严格小于天数门槛，已完成订单数可等于上限。 */
        public Qualification qualify(CustomerRuleVO rule) {
            if (profile == null || profile.accountCreatedAt() == null || profile.accountCreatedAt().isAfter(now)
                    || profile.completedOrderCount() == null || profile.completedOrderCount() < 0) {
                return Qualification.UNAVAILABLE;
            }
            boolean registeredRecently = profile.accountCreatedAt().isAfter(now.minus(Duration.ofDays(rule.newCustomerDays())));
            return registeredRecently && profile.completedOrderCount() <= rule.maxCompletedOrders()
                    ? Qualification.NEW : Qualification.RETURNING;
        }
    }
}
