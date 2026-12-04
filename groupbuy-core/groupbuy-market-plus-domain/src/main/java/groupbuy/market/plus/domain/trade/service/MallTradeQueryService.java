package groupbuy.market.plus.domain.trade.service;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.entity.LockOrderEntity;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Objects;

/** 按已认证的商城与商家查询交易，并校验重复锁单的原始意图。 */
@Service
public class MallTradeQueryService {

    @Resource
    private TradeRepository repository;

    /** 返回该商家订单，其他归属与不存在统一处理。 */
    public LockOrderEntity order(ActivityOwnerVO owner, String outTradeNo) {
        LockOrderEntity order = repository.findMallOrder(owner, outTradeNo);
        if (order == null) {
            throw failure(ResponseCodeEnum.E0013);
        }
        return order;
    }

    /** 查询归属内组队的状态与截止时间。 */
    public TeamProgressVO teamProgress(ActivityOwnerVO owner, String teamId) {
        return repository.getTeamProgress(owner, teamId);
    }

    /** 校验已存在的商城订单号是否可安全回放。 */
    public LockOrderEntity findLockReplay(ActivityOwnerVO owner, String outTradeNo, LockIntent intent) {
        LockOrderEntity order = repository.findMallOrder(owner, outTradeNo);
        if (order == null) {
            if (repository.mallOrderExists(owner.getMallId(), outTradeNo)) {
                throw failure(ResponseCodeEnum.E0051);
            }
            return null;
        }
        if (!Objects.equals(order.getUserId(), intent.userId())
                || !Objects.equals(order.getExternalGoodsId(), intent.goodsId())
                || !Objects.equals(order.getActivityId(), intent.activityId())
                || !Objects.equals(order.getRequestedTeamId(), intent.teamId())
                || !Objects.equals(order.getRequestedInviteId(), intent.inviteId())
                || !Objects.equals(order.getRequestedTierId(), intent.tierId())) {
            throw failure(ResponseCodeEnum.E0051);
        }
        return order;
    }

    /** 需要与首次锁单核对的商城业务参数。 */
    public record LockIntent(String userId, String goodsId, Long activityId, String teamId, String inviteId, Long tierId) {}

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
