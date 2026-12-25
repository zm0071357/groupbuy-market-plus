package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeamOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface GroupBuyTeamOrderDao {
    /** 按商城、店铺、交易单号锁定已退单且已支付的原单。 */
    GroupBuyTeamOrder lockRefundedMallOrder(GroupBuyTeamOrder key);

    /** 仅在尚未收到整单退款成功回报时写入。 */
    int confirmMallRefund(GroupBuyTeamOrder order);


    /** 按商城和商家查询商城订单。 */
    GroupBuyTeamOrder findMallOrder(GroupBuyTeamOrder order);

    /** 按商城单号读取订单和实际归属，用于锁单回放。 */
    GroupBuyTeamOrder findMallOrderForReplay(@Param("mallId") String mallId, @Param("outTradeNo") String outTradeNo);

    /** 锁定已知内部编号的同归属订单，用于结算或退单。 */
    GroupBuyTeamOrder getScopedOrderForUpdate(GroupBuyTeamOrder order);

    /** 查询本商城同一组队内已支付的商城单号，供成团通知使用。 */
    List<GroupBuyTeamOrder> getScopedCompleteTeamOrders(GroupBuyTeamOrder order);

    /** 读取该团剩余未支付的锁单，按订单编号顺序进行关单。 */
    List<GroupBuyTeamOrder> listScopedUnpaidTeamOrders(GroupBuyTeamOrder order);

    /** 查询商城团历次超时处理完成的商城订单号。 */
    List<String> listScopedTimeoutTradeNos(GroupBuyTeamOrder order);

    /** 从初始状态结算已锁定的同归属订单。 */
    Integer updateScopedOrderStatusComplete(GroupBuyTeamOrder order);

    /** 记录已关闭订单的有效支付，要求此前支付时间为空。 */
    Integer recordScopedLatePayment(GroupBuyTeamOrder order);

    /**
     * 用户参与活动次数
     * @param groupBuyTeamOrderReq
     * @return
     */
    Integer checkUserTakeActivityCount(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 用户参与自身拼团次数
     * @param groupBuyTeamOrderReq
     * @return
     */
    Integer checkUserTakeTeamCount(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 新增用户拼团订单
     * @param groupBuyTeamOrder
     */
    void insert(GroupBuyTeamOrder groupBuyTeamOrder);

    /**
     * 获取未支付的锁单订单
     * @param groupBuyTeamOrderReq
     * @return
     */
    GroupBuyTeamOrder getNoPayLockOrderByOutTradeNo(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 锁单订单的支付情况
     * @param groupBuyTeamOrderReq
     * @return
     */
    GroupBuyTeamOrder checkLockOrderStatusByOutTradeNo(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 更新订单状态为消费完成
     * @param groupBuyTeamOrderReq
     * @return
     */
    Integer updateOrderStatusComplete(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 根据组队ID获取拼团完成的外部交易单号列表
     * @param teamId 组队ID
     * @return
     */
    List<GroupBuyTeamOrder> getCompleteTeamOutTradeNoList(String teamId);

    /**
     * 查询用户的组队ID集合
     * @param groupBuyTeamOrderReq
     * @return
     */
    List<String> getUserTeamIdList(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 查询用户未参与的组队ID集合
     * @param groupBuyTeamOrderReq
     * @param limitCount
     * @return
     */
    List<String> getRandomTeamIdList(@Param("groupBuyTeamOrderReq") GroupBuyTeamOrder groupBuyTeamOrderReq, @Param("limitCount") Integer limitCount);

    /**
     * 查询预退单订单
     * @param groupBuyTeamOrderReq
     * @return
     */
    GroupBuyTeamOrder getPreRefundOrder(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /** 获取指定组队内订单的当前团长标记，由持有组队写锁的退单事务调用。 */
    Integer getOrderHeaderFlag(@Param("teamId") String teamId, @Param("orderId") String orderId);

    /**
     * 获取新团长ID
     * @param teamId 拼团组队ID
     * @return
     */
    String getNewHeaderUserId(@Param("teamId") String teamId);

    /**
     * 更新用户为新团长 - 仅更新本组队内该用户的订单
     * @param teamId 拼团组队ID
     * @param newHeaderUserId 新团长用户ID
     */
    Integer updateUserIsHeader(@Param("teamId") String teamId, @Param("userId") String newHeaderUserId);

    /**
     * 更新订单状态为退单
     * @param groupBuyTeamOrderReq
     * @return
     */
    Integer updateOrderStatusRefund(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 获取超时的拼团订单集合
     * @param timeoutTeamIdList 超时的拼团组队ID集合
     * @return
     */
    List<GroupBuyTeamOrder> getTimeoutOrderPage(@Param("timeoutTeamIdList") List<String> timeoutTeamIdList,
                                               @Param("afterOrderId") long afterOrderId, @Param("limit") int limit);

    /**
     * 更新订单的退款外部单号和退款完成时间
     * @param groupBuyTeamOrderReq
     * @return
     */
    Integer updateRefundNoAndRefundTime(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /**
     * 检查邀请人是否在拼团组队中
     * @param groupBuyTeamOrderReq
     * @return
     */
    Integer checkUserInTeam(GroupBuyTeamOrder groupBuyTeamOrderReq);

    /** 成团时只推进同归属的已付订单。 */
    int settlePaidTeamOrders(GroupBuyTeamOrder key);

    /** 旧退款消息只有用户和外部单号，锁定至多两笔候选以识别歧义。 */
    List<GroupBuyTeamOrder> legacyRefundCandidates(GroupBuyTeamOrder key);
}
