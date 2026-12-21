package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.ShopDailyPublication;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 按商城、店铺与日常活动编号串行处理开场、对账及关闭。 */
@Mapper
public interface ShopDailyPublicationDao {
    /** 首次请求留存日常活动归属与编号，并取得幂等记录写锁。 */
    void reserve(@Param("owner") ActivityOwnerVO owner, @Param("dailyId") String dailyId);

    /** 读取已锁定的生效记录。 */
    ShopDailyPublication lock(@Param("owner") ActivityOwnerVO owner, @Param("dailyId") String dailyId);

    /** 读取已生效的核心编号，已结束也保留。 */
    Long findActivityId(@Param("owner") ActivityOwnerVO owner, @Param("dailyId") String dailyId);

    /** 写入首次生效的核心编号和报价。 */
    int record(@Param("owner") ActivityOwnerVO owner, @Param("dailyId") String dailyId,
               @Param("activityId") long activityId, @Param("request") String request);

    /** 结束日常活动，阻止晚到或重复的生效请求。 */
    int stop(@Param("owner") ActivityOwnerVO owner, @Param("dailyId") String dailyId);
}
