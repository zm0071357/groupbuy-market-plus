package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.infrastructure.dao.po.SkipGroupAccount;
import groupbuy.market.plus.infrastructure.dao.po.SkipGroupRecord;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupPolicyVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 同一账户的时间及次数变更由数据库串行处理。 */
@Mapper
public interface SkipGroupDao {
    /** 读取商城当前门槛，未配置时由 SQL 返回默认值。 */
    int getRequiredOrders(@Param("mallId") String mallId);

    /** 读取用户免拼账户。 */
    SkipGroupAccount getAccount(SkipGroupAccount scope);

    /** 创建账户或锁定已有账户。 */
    void ensureAccount(SkipGroupAccount scope);

    /** 余额充足时占用一次。 */
    int reserve(SkipGroupAccount scope);

    /** 更新同一账户计数。 */
    int updateCounts(SkipGroupAccount scope);

    /** 查询订单累计或占用记录。 */
    SkipGroupRecord getRecordForUpdate(String orderId);

    /** 插入一笔累计或占用记录。 */
    void insertRecord(SkipGroupRecord record);

    /** 按原状态更新记录，避免重复扣除或归还。 */
    int updateRecord(@Param("orderId") String orderId, @Param("from") String from, @Param("to") String to);

    /** 消费时读取并共享锁定商城开关，避免并发关闭后按旧配置扣减。 */
    SkipGroupPolicyVO policy(@Param("mallId") String mallId, @Param("lock") boolean lock);

    /** 只从成团前已有的余额直接扣一次。 */
    int spend(@Param("mallId") String mallId, @Param("userId") String userId, @Param("threshold") int threshold);
}
