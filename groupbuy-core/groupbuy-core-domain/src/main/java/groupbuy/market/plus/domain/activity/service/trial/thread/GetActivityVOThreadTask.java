package groupbuy.market.plus.domain.activity.service.trial.thread;

import groupbuy.market.plus.domain.activity.adapter.repository.ActivityRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityVO;
import groupbuy.market.plus.domain.activity.model.valobj.SCSkuActivityVO;

import java.util.concurrent.Callable;

/**
 * 异步任务 - 查询活动配置
 */
public class GetActivityVOThreadTask implements Callable<ActivityVO> {

    private final String goodId;

    private final String source;

    private final String channel;

    private final ActivityOwnerVO owner;

    private final ActivityRepository activityRepository;

    public GetActivityVOThreadTask(String goodId, String source, String channel, ActivityOwnerVO owner,
                                   ActivityRepository activityRepository) {
        this.goodId = goodId;
        this.source = source;
        this.channel = channel;
        this.owner = owner;
        this.activityRepository = activityRepository;
    }

    @Override
    public ActivityVO call() throws Exception {
        boolean legacy = owner == null || owner.isLegacy();
        SCSkuActivityVO scSkuActivityVO = legacy
                ? activityRepository.getSCSkuActivityByGoodsIdWithSC(goodId, source, channel)
                : activityRepository.getScopedActivityMapping(goodId, owner);
        if (scSkuActivityVO == null) {
            return null;
        }
        ActivityVO activity = legacy
                ? activityRepository.getActivityById(scSkuActivityVO.getActivityId())
                : activityRepository.getScopedActivityById(scSkuActivityVO.getActivityId(), owner);
        if (activity != null) {
            activity.setTiers(scSkuActivityVO.getTiers());
            activity.setSkipGroupPrice(scSkuActivityVO.getSkipGroupPrice());
            activity.setCampaignOriginalPrice(scSkuActivityVO.getCampaignOriginalPrice());
            activity.setEligibilityShopId(scSkuActivityVO.getEligibilityShopId());
            activity.setCustomerRule(scSkuActivityVO.getCustomerRule());
        }
        return activity;
    }
}
