package groupbuy.market.plus.domain.trade.adapter.repository;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.model.aggregate.LockOrderAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.RefundOrderAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.RefundThreadTaskAggregate;
import groupbuy.market.plus.domain.trade.model.aggregate.SettleOrderAggregate;
import groupbuy.market.plus.domain.trade.model.entity.*;
import groupbuy.market.plus.domain.trade.model.valobj.TeamProgressVO;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupPolicyVO;
import groupbuy.market.plus.domain.trade.model.valobj.SkipGroupBalanceVO;
import groupbuy.market.plus.domain.trade.model.valobj.RefundNotifyTasks;
import groupbuy.market.plus.domain.trade.model.valobj.TimedOutMallTeamVO;
import groupbuy.market.plus.domain.trade.model.valobj.TimeoutOrderVO;
import groupbuy.market.plus.domain.trade.model.valobj.TimeoutTeamVO;

import java.util.Date;
import java.util.List;
import java.util.Optional;

public interface TradeRepository {

    /** 按商城和商家定位已有活动。 */
    ActivityEntity getActivityById(ActivityOwnerVO owner, Long activityId);

    /** 在活动归属下统计用户参与次数。 */
    Integer checkUserTakeActivityCount(ActivityOwnerVO owner, Long activityId, String userId);

    /** 在组队归属下统计用户参与次数。 */
    Integer checkUserTakeTeamCount(ActivityOwnerVO owner, String teamId, String userId);

    /** 按商城与商家范围查询商城订单的当前状态及锁单快照。 */
    LockOrderEntity findMallOrder(ActivityOwnerVO owner, String outTradeNo);

    /** 按商城单号读取回放快照，归属或单号不一致时报告冲突。 */
    LockOrderEntity findMallOrderForReplay(ActivityOwnerVO owner, String outTradeNo);

    /** 获取商城商家范围内的组队进度。 */
    TeamProgressVO getTeamProgress(ActivityOwnerVO owner, String teamId);

    /** 获取商城商家范围内的组队。 */
    GroupBuyTeamEntity getTeamById(ActivityOwnerVO owner, String teamId);

    /** 获取归属范围内有效的邀请记录。 */
    InviteEntity getInvite(ActivityOwnerVO owner, String inviteId);

    /** 在商城商家归属范围内为团员签发邀请码。 */
    InviteEntity invite(ActivityOwnerVO owner, String userId, String teamId);

    /** 检查指定商城商家范围内的组队成员资格。 */
    Integer checkUserInTeam(ActivityOwnerVO owner, String userId, String teamId);

    /** 在已关闭或已退订单上记录迟到的付款时间，重复确认返回同一结果。 */
    boolean recordLatePayment(LockOrderEntity order, Date payTime);

    /**
     * 根据活动ID获取活动
     * @param activityId 活动ID
     * @return
     */
    ActivityEntity getActivityById(Long activityId);

    /**
     * 用户参与活动次数
     * @param activityId 活动ID
     * @param userId 用户ID
     * @return
     */
    Integer checkUserTakeActivityCount(Long activityId, String userId);

    /**
     * 用户参与自身拼团次数
     * @param teamId 组队ID
     * @param userId 用户ID
     * @return
     */
    Integer checkUserTakeTeamCount(String teamId, String userId);

    /**
     * 锁单
     * @param lockOrderAggregate
     * @return
     */
    LockOrderEntity lockOrder(LockOrderAggregate lockOrderAggregate);

    /**
     * 获取未支付的锁单订单
     * @param userId 用户ID
     * @param outTradeNo 外部交易单号
     * @return
     */
    LockOrderEntity getNoPayLockOrderByOutTradeNo(String userId, String outTradeNo);

    /**
     * 获取拼团进度
     * @param teamId 组队ID
     * @return
     */
    TeamProgressVO getTeamProgress(String teamId);

    /**
     * 锁单订单的支付情况
     * @param userId 用户ID
     * @param outTradeNo 外部交易单号
     * @return
     */
    LockOrderEntity checkLockOrderStatusByOutTradeNo(String userId, String outTradeNo);

    /**
     * 根据组队ID获取组队
     * @param teamId 组队ID
     * @return
     */
    GroupBuyTeamEntity getTeamById(String teamId);

    /**
     * SC黑名单
     * @param resource 来源
     * @param channel 渠道
     * @return
     */
    boolean isBlack(String resource, String channel);

    /**
     * 结算
     * @param settleOrderAggregate
     * @return
     */
    NotifyTaskEntity settleOrder(SettleOrderAggregate settleOrderAggregate);

    /**
     * 获取未完成的拼团完成回调通知任务集合
     * @return
     */
    List<NotifyTaskEntity> getUnNotifyTeamSuccessTask();

    /**
     * 更新回调任务状态为完成
     * @param taskId 回调任务ID
     * @return
     */
    int updateNotifyTaskSuccess(String taskId);

    /**
     * 更新回调任务状态为重试
     * @param taskId 回调任务ID
     * @return
     */
    int updateNotifyTaskRetry(String taskId);

    /**
     * 更新回调任务状态为失败
     * @param taskId 回调任务ID
     * @return
     */
    int updateNotifyTaskFail(String taskId);

    /**
     * 抢占库存
     * @param target 目标量
     * @param validTime 拼团有效时间
     * @param teamStockOccupyKey 抢占Key
     * @param teamStockRecoverKey 恢复Key
     * @return
     */
    boolean occupyTeamStock(Integer target, Integer validTime, String teamStockOccupyKey, String teamStockRecoverKey);

    /**
     * 锁单失败时恢复可用位置
     * @param teamStockRecoverKey 恢复Key
     * @param validTime 拼团有效时间（分钟），用于设置恢复Key的过期时间
     */
    Long recoverTeamStock(String teamStockRecoverKey, Integer validTime);

    /**
     * 退单时恢复可用位置 - 按订单幂等，同一订单只恢复一次
     * @param teamStockRecoverKey 恢复Key
     * @param orderId 订单ID
     * @param validTime 拼团有效时间（分钟），用于设置防重标记的过期时间
     * @return 恢复后的恢复量，该订单已恢复过时返回null
     */
    Long recoverTeamStockOnce(String teamStockRecoverKey, String orderId, Integer validTime);

    /**
     * 获取退单所需数据聚合
     * @param preRefundEntity
     * @return
     */
    RefundThreadTaskAggregate getRefundThreadTaskResAggregate(PreRefundEntity preRefundEntity);

    /**
     * 退单 - 拼团组队未完成 - 未支付
     * @param teamInCompleteUnPaidRefundAggregate 退单聚合
     * @return
     */
    RefundNotifyTasks teamInCompleteUnPaidRefund(RefundOrderAggregate teamInCompleteUnPaidRefundAggregate);

    /**
     * 退单 - 拼团组队未完成 - 已支付
     * @param teamInCompletePaidRefundAggregate 退单聚合
     * @return
     */
    RefundNotifyTasks teamInCompletePaidRefund(RefundOrderAggregate teamInCompletePaidRefundAggregate);

    /**
     * 退单 - 拼团组队完成 - 已支付
     * @param teamCompletePaidRefundAggregate 退单聚合
     * @return
     */
    NotifyTaskEntity teamCompletePaidRefund(RefundOrderAggregate teamCompletePaidRefundAggregate);

    /** 读取数据库当前时间，固定本轮扫描的判断时点。 */
    Date getTimeoutScanCutoff();

    /** 为已停止售卖的待成团组队补写截止时间，返回本批更新数量。 */
    int openExpiredPaymentWindows(Date cutoff, int limit);

    /** 按补报截止时间和记录主键读取下一批超时组队。 */
    List<TimeoutTeamVO> getTimeoutTeamPage(Date cutoff, TimeoutTeamVO afterTeam, int limit);

    /** 从本批超时组队查询可能虚拟成团的商城组队。 */
    List<TimedOutMallTeamVO> findMallTeamsReadyForVirtualCompletion(List<String> timeoutTeamIdList);

    /** 在锁住组队后重新校验，成团、关单和结果通知必须一次提交。 */
    boolean completeExpiredVirtualTeam(ActivityOwnerVO owner, String teamId);

    /** 将超时且没有有效订单的旧链路组队标记为失败，返回更新数量。 */
    int failExpiredLegacyTeams(List<String> timeoutTeamIdList);

    /** 按超时时间读取本批次可尝试关闭的商城组队。 */
    List<TimedOutMallTeamVO> findMallTeamsReadyToFail(List<String> timeoutTeamIdList);

    /**
     * 在当前事务中尝试标记商城组队失败，成功时返回由该团超时处理的商城订单号。
     * 未更新组队时返回 Optional.empty，更新成功但无需处理订单时返回空列表。
     */
    Optional<List<String>> failTimedOutMallTeam(ActivityOwnerVO owner, String teamId);

    /** 按订单记录主键读取本批超时组队内的下一批有效订单。 */
    List<TimeoutOrderVO> getTimeoutOrderPage(List<String> timeoutTeamIdList, long afterOrderId, int limit);

    /**
     * 获取未完成的退单回调通知任务集合
     * @return
     */
    List<NotifyTaskEntity> getUnNotifyOrderRefundTask();

    /**
     * 获取未完成的团长退单补偿回调通知任务集合
     * @return
     */
    List<NotifyTaskEntity> getUnNotifyHeaderRefundTask();

    /**
     * 更新订单的退款外部单号和退款完成时间
     * @param userId 用户ID
     * @param outTradeNo 外部交易单号
     * @param outRefundNo 退款外部交易单号
     * @param outRefundNoCompleteTime 退款完成时间
     * @return 是否更新到本系统的拼团订单（外部退款消息可能不属于拼团订单）
     */
    boolean updateRefundNoAndRefundTime(String userId, String outTradeNo, String outRefundNo, Date outRefundNoCompleteTime);

    /**
     * 生成唯一邀请码
     * @param userId 邀请人ID
     * @param teamId 拼团组队ID
     * @return
     */
    InviteEntity invite(String userId, String teamId);

    /**
     * 检查邀请人是否在拼团组队中
     * @param inviteUserId 邀请人ID
     * @param teamId 拼团组队ID
     * @return
     */
    Integer checkUserInTeam(String inviteUserId, String teamId);

    /**
     * 获取邀请返利
     * @param inviteId 邀请码信息
     * @return
     */
    InviteEntity getInvite(String inviteId);

    /**
     * 邀请返利失效
     * @param timeoutTeamIdList 超时的拼团ID集合
     */
    void inviteExpire(List<String> timeoutTeamIdList);
    /** 获取用户在当前来源渠道的免拼次数与累计进度。 */
    SkipGroupBalanceVO getSkipGroupBalance(String userId, String source, String channel);

    /** 查询商城及店铺范围内的用户免拼机会。 */
    SkipGroupBalanceVO getSkipGroupBalance(ActivityOwnerVO owner, String userId, String source, String channel);


    /** 在原组队事务内复核订单、扣次、结算并生成成团通知。 */
    void skipGroup(LockOrderEntity order);

    /** 查询商城免拼配置。 */
    SkipGroupPolicyVO skipGroupPolicy(String mallId);

    /** 按当前门槛计算本商城账户余额。 */
    SkipGroupBalanceVO mallSkipGroupBalance(String mallId, String userId, int threshold);
}
