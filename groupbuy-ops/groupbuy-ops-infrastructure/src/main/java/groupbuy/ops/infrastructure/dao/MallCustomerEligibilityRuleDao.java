package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.MallCustomerEligibilityRulePO;
import org.apache.ibatis.annotations.Param;

/** 按商城读写老带新配置表。 */
public interface MallCustomerEligibilityRuleDao {
    /** 读取一个商城的两项门槛。 */
    MallCustomerEligibilityRulePO find(@Param("mallId") String mallId);

    /** 在同一个 SQL 语句中写入两项门槛。 */
    void save(@Param("mallId") String mallId, @Param("newCustomerDays") int newCustomerDays,
              @Param("maxCompletedOrders") int maxCompletedOrders);
}
