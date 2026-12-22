package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.ShopDailyActivityPO;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 读写单店日常活动和生效执行记录。 */
public interface ShopDailyActivityDao {
    /** 锁住归属商城的店铺关联，串行校验本店活动排期。 */
    String lockShop(@Param("mallId") String mallId, @Param("merchantId") String merchantId);

    /** 读取活动排期。 */
    ShopDailyActivityPO find(@Param("mallId") String mallId, @Param("merchantId") String merchantId, @Param("id") String id);

    /** 锁定指定归属的排期。 */
    ShopDailyActivityPO findForUpdate(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                     @Param("id") String id);

    /** 分页读取本店活动。 */
    List<ShopDailyActivityPO> list(@Param("mallId") String mallId, @Param("merchantId") String merchantId,
                                  @Param("offset") int offset, @Param("limit") int limit);

    /** 判断候选排期是否与同店同 SKU 的其他占用记录重叠。 */
    int overlaps(ShopDailyActivityPO candidate);

    /** 保存草稿。 */
    int insert(ShopDailyActivityPO row);

    /** 通过原版本判断是否抢到更新权。 */
    int replace(@Param("expected") long expected, @Param("row") ShopDailyActivityPO row);

    /** 读取到期任务。 */
    List<ShopDailyActivityPO> due(@Param("now") Instant now, @Param("limit") int limit);
}
