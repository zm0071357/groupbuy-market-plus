package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.ShopNotificationPO;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 管理商铺审核通知的记录与租约。 */
public interface IShopNotificationDao {
    /** 在审核事务内追加一个渠道的任务。 */
    int insert(ShopNotificationPO row);

    /** 查询本轮到期的候选任务。 */
    List<ShopNotificationPO> due(@Param("now") Instant now, @Param("maxAttempts") int maxAttempts, @Param("limit") int limit);

    /** 对候选任务原子获取租约。 */
    int claim(@Param("id") long id, @Param("leaseId") String leaseId, @Param("now") Instant now,
              @Param("leaseUntil") Instant leaseUntil, @Param("expectedAttempts") int expectedAttempts,
              @Param("maxAttempts") int maxAttempts);

    /** 按租约确认已投递。 */
    int succeed(@Param("id") long id, @Param("leaseId") String leaseId, @Param("now") Instant now);

    /** 按租约安排下一次投递或转到失败终态。 */
    int fail(@Param("id") long id, @Param("leaseId") String leaseId, @Param("nextAttempt") Instant nextAttempt,
             @Param("terminal") boolean terminal, @Param("now") Instant now);
}
