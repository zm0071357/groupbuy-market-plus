package groupbuy.market.plus.domain.activity.adapter.repository;

import groupbuy.market.plus.domain.activity.model.entity.IndexTeamEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityVO;
import groupbuy.market.plus.domain.activity.model.valobj.SCSkuActivityVO;
import groupbuy.market.plus.domain.activity.model.valobj.SkuVO;
import groupbuy.market.plus.domain.activity.model.valobj.StatisticsVO;

import java.util.List;

public interface ActivityRepository {

    /**
     * 根据商品ID获取拼团商品
     * @param goodsId 商品ID
     * @return
     */
    SkuVO getSkuByGoodsId(String goodsId);

    /** 按商城和商家的外部商品号读取中台商品。 */
    SkuVO getScopedSkuByGoodsId(String goodsId, ActivityOwnerVO owner);

    /**
     * 根据活动ID获取活动
     * @param activityId 活动ID
     * @return
     */
    ActivityVO getActivityById(Long activityId);

    /** 在商城商家的归属内读取活动。 */
    ActivityVO getScopedActivityById(Long activityId, ActivityOwnerVO owner);

    /**
     * 查询商品活动关联
     * @param goodsId 商品ID
     * @param source 来源
     * @param channel 渠道
     * @return
     */
    SCSkuActivityVO getSCSkuActivityByGoodsIdWithSC(String goodsId, String source, String channel);

    /** 查询同归属的商品与活动映射。 */
    SCSkuActivityVO getScopedActivityMapping(String goodsId, ActivityOwnerVO owner);

    /**
     * 降级拦截
     * @return
     */
    boolean downgradeSwitch();

    /**
     * 切量拦截
     * @param userId 用户ID
     * @return
     */
    boolean cutRange(String userId);

    /**
     * 获取个人拼团组队
     * @param activityId 活动ID
     * @param userId 用户ID
     * @param goodsId 商品ID
     * @param source 来源
     * @param channel 渠道
     * @param userTeamCount 数量
     * @return
     */
    List<IndexTeamEntity> getUserTeam(Long activityId, String userId, String goodsId, String source, String channel,
                                    Integer userTeamCount, ActivityOwnerVO owner);

    /**
     * 获取随机拼团组队
     * @param activityId 活动ID
     * @param userId 用户ID
     * @param goodsId 商品ID
     * @param source 来源
     * @param channel 渠道
     * @param randomTeamCount 数量
     * @return
     */
    List<IndexTeamEntity> getRandomTeam(Long activityId, String userId, String goodsId, String source, String channel,
                                      Integer randomTeamCount, ActivityOwnerVO owner);

    /**
     * 查询统计信息
     * @param activityId 活动ID
     * @param goodsId 商品ID
     * @return
     */
    StatisticsVO getStatistics(Long activityId, String goodsId, ActivityOwnerVO owner);

}
