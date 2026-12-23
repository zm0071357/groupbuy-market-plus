package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.MallSkipGroupThresholdPO;
import org.apache.ibatis.annotations.Param;

/** 读写运营服务与拼团核心共用的免拼设置表。 */
public interface MallSkipGroupThresholdDao {

    /** 查询指定商城的免拼设置，缺少配置时返回 null。 */
    MallSkipGroupThresholdPO find(@Param("mallId") String mallId);

    /** 写入或更新指定商城的免拼设置。 */
    void save(@Param("mallId") String mallId, @Param("enabled") boolean enabled,
              @Param("requiredOrders") int requiredOrders);
}
