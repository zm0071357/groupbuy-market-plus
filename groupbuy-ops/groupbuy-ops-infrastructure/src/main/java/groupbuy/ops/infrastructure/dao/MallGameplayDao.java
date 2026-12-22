package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.MallGameplayPO;
import org.apache.ibatis.annotations.Param;

/** 读写商城玩法授权，活动发布与授权变更使用同一行锁。 */
public interface MallGameplayDao {
    int ensureExists(@Param("mallId") String mallId);

    MallGameplayPO view(@Param("mallId") String mallId);

    Integer lock(@Param("mallId") String mallId);

    int update(@Param("mallId") String mallId, @Param("mask") int mask);
}
