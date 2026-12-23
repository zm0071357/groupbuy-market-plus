package groupbuy.market.plus.domain.trade.service.lock.filter;

import groupbuy.market.plus.domain.trade.model.entity.CheckLockEntity;
import groupbuy.market.plus.domain.trade.model.entity.CheckLockResEntity;
import groupbuy.market.plus.domain.trade.model.entity.GroupBuyTeamEntity;
import groupbuy.market.plus.domain.trade.model.valobj.CustomerRuleVO;
import groupbuy.market.plus.domain.trade.service.lock.CustomerEligibilityService;
import groupbuy.market.plus.domain.trade.service.lock.factory.LockOrderLinkFactory;
import groupbuy.market.plus.types.design.framework.link.multition.handler.LogicHandler;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Objects;

/** 在邀请码解析和组队校验后，验证老带新开团或参团资格。 */
@Service
public class CustomerEligibilityFilter implements LogicHandler<CheckLockEntity, LockOrderLinkFactory.DynamicContext, CheckLockResEntity> {

    @Resource
    private CustomerEligibilityService customerEligibilityService;

    @Override
    public CheckLockResEntity apply(CheckLockEntity request, LockOrderLinkFactory.DynamicContext context) throws Exception {
        GroupBuyTeamEntity team = context.getJoinedTeam();
        // 参团以开团时保存的开关为准，兼容字段的历史店铺值只表示已启用。
        boolean oldBringsNewEnabled = (team == null ? request.getEligibilityShopId() : team.getEligibilityShopId()) != null;
        if (oldBringsNewEnabled) {
            CustomerRuleVO rule = team == null ? customerEligibilityService.openingRule(request.getOwner(), request.getActivityCustomerRule())
                    : Objects.requireNonNullElse(team.getCustomerRule(), CustomerRuleVO.DEFAULT);
            ResponseCodeEnum rejection = customerEligibilityService.assess(request.getOwner(), request.getUserId())
                    .qualify(rule).rejection(team != null);
            if (rejection != null) {
                throw new AppException(rejection.getCode(), rejection.getInfo());
            }
            if (team == null) {
                // 持久化同一份已通过的门槛，避免资格查询期间配置变化导致新团规则不一致。
                context.setOpeningCustomerRule(rule);
            }
        }
        return next(request, context);
    }
}
