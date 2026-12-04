package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.Activity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ActivityDao {
    Activity getActivityById(Long activityId);

    /** 查询商城商家下的有效活动。 */
    Activity getScopedActivityById(@Param("activityId") Long activityId, @Param("owner") ActivityOwnerVO owner);

    /** 命中运营活动时锁行，与下架串行，重新确认开团时间和开关。 */
    Activity getManagedOpeningForUpdate(Long activityId);

    /** 锁定商城商家下的活动，与下架操作串行检查开团条件。 */
    Activity getScopedManagedOpeningForUpdate(@Param("activityId") Long activityId,
                                              @Param("owner") ActivityOwnerVO owner);

    /** 创建已发布的档位活动。 */
    int insertManaged(Activity activity);
}
