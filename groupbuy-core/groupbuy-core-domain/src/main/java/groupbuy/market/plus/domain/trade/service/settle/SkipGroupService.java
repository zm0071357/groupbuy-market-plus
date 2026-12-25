package groupbuy.market.plus.domain.trade.service.settle;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupPolicyVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

/** 商城用户在支付后对原团发起免拼。 */
@Service
public class SkipGroupService {
    @Resource
    private TradeRepository repository;

    /** 鉴权商城和商家共同定位原单，用户必须与交易用户一致。 */
    public String complete(ActivityOwnerVO owner, String userId, String outTradeNo) {
        validateId(userId);
        if (outTradeNo == null || !outTradeNo.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) {
            throw invalid();
        }
        LockOrderEntity order = repository.findMallOrder(owner, outTradeNo);
        if (order == null || !userId.equals(order.getUserId())) {
            throw new AppException(ResponseCodeEnum.E0013.getCode(), ResponseCodeEnum.E0013.getInfo());
        }
        repository.skipGroup(order);
        return order.getTeamId();
    }

    /** 返回同一门槛下的可用余额及下次所需订单数。 */
    public Balance balance(String mallId, String userId) {
        validateId(userId);
        SkipGroupPolicyVO policy = repository.skipGroupPolicy(mallId);
        return new Balance(policy, repository.mallSkipGroupBalance(mallId, userId, policy.threshold()));
    }

    /** 查询时刻的商城配置与账户进度。 */
    public record Balance(SkipGroupPolicyVO policy, SkipGroupBalanceVO progress) {}

    private void validateId(String id) {
        if (StringUtils.isBlank(id) || id.length() > 32 || !id.equals(id.strip()) || id.codePoints().anyMatch(Character::isISOControl)) {
            throw invalid();
        }
    }

    private AppException invalid() {
        return new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(), ResponseCodeEnum.ILLEGAL_PARAMETER.getInfo());
    }
}
