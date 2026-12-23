package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;
import org.apache.ibatis.annotations.Param;

/** 读取商城经营设置，活动发布与配置修改使用同一行锁。 */
public interface MallGameplayDao {
    int ensureExists(@Param("mallId") String mallId);

    /** 读取商城的经营选择，活动提交时读取最新数据。 */
    MallActivityPolicy activityPolicy(@Param("mallId") String mallId, @Param("lock") boolean lock);

    /** 读取商城免拼开关，活动提交时读取最新数据。 */
    Boolean skipGroupEnabled(@Param("mallId") String mallId, @Param("lock") boolean lock);

}
