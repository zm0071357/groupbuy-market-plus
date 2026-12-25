package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeam;
import groupbuy.market.plus.infrastructure.dao.po.GroupBuyTeamStatistics;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;
import java.util.Set;

@Mapper
public interface GroupBuyTeamDao {

    /** 自然停止售卖后，为待成团组队固定补报截止时间。 */
    int openExpiredPaymentWindows(@Param("cutoff") Date cutoff, @Param("limit") int limit);

    /** 支付补报可能先于超时扫描到达，在组队行锁下固定该团窗口。 */
    int openTeamPaymentWindow(@Param("teamId") String teamId);

    /** 返回组队锁内刚固定的补报截止时间。 */
    Date getPaymentReportDeadline(@Param("teamId") String teamId);

    /** 手动下架时提前停止组队售卖，并固定补报截止时间。 */
    int stopActivityTeamSales(@Param("owner") ActivityOwnerVO owner,
                              @Param("activityId") long activityId);

    /** 平台违规下架时，禁止所有在途组队使用虚拟成团。 */
    int blockActivityVirtualCompletion(@Param("owner") ActivityOwnerVO owner, @Param("activityId") long activityId);

    /** 分批获取已过补报截止且可能满足虚拟成团条件的组队。 */
    List<GroupBuyTeam> listVirtualTeamsReadyToComplete(@Param("timeoutTeamIdList") List<String> timeoutTeamIdList);

    /** 将满足虚拟成团条件的组队置为成功，保存本次补足名额。 */
    int completeVirtualTeam(GroupBuyTeam team);

    /** 按商城及商家范围查询组队。 */
    GroupBuyTeam getScopedTeam(GroupBuyTeam team);

    /** 按商城及商家范围锁定组队。 */
    GroupBuyTeam getScopedTeamForUpdate(GroupBuyTeam team);

    /** 仅为归属范围内仍可参团的组队增加名额。 */
    Integer incrementScopedLockCount(GroupBuyTeam team);

    /** 仅为归属范围内仍在拼单的组队增加付款人数。 */
    Integer incrementScopedCompleteCount(GroupBuyTeam team);

    /** 达到人数时将归属范围内的组队标记为成功。 */
    Integer completeScopedTeam(GroupBuyTeam team);

    /**
     * 新增拼团组队
     * @param groupBuyTeam
     */
    void insert(GroupBuyTeam groupBuyTeam);

    /**
     * 更新锁单量
     * @param teamId 组队ID
     * @return
     */
    Integer updateLockCount(String teamId);

    /**
     * 根据组队ID获取组队进度
     * @param teamId 组队ID
     * @return
     */
    GroupBuyTeam getTeamProgress(String teamId);

    /**
     * 根据组队ID获取组队
     * @param teamId 组队ID
     * @return
     */
    GroupBuyTeam getTeamById(String teamId);

    /** 在交易写事务中锁定指定组队，统一组队和订单的加锁顺序。 */
    GroupBuyTeam getTeamByIdForUpdate(String teamId);

    /**
     * 更新拼团组队进度 - 完成数量+1
     * @param teamId 组队ID
     * @return
     */
    Integer updateTeamAddCompleteCount(String teamId);

    /**
     * 更新拼团组队状态为完成 - 仅当完成量达到目标量时更新成功
     * @param teamId 组队ID
     * @return 更新行数，1表示本次结算使拼团完成
     */
    Integer updateTeamStatusComplete(String teamId);

    /**
     * 按活动与商品聚合统计拼团组队
     * @param groupBuyTeamReq 活动ID、商品ID
     * @return 组队总数、完成组队数、完成组队的参团人数
     */
    GroupBuyTeamStatistics getTeamStatistics(GroupBuyTeam groupBuyTeamReq);

    /**
     * 根据组队ID集合查询用户组队信息
     * @param teamIdList 组队ID集合
     * @param limitCount 数量
     * @return
     */
    List<GroupBuyTeam> getUserTeam(@Param("teamIdList") List<String> teamIdList, @Param("limitCount") Integer limitCount,
                                   @Param("owner") ActivityOwnerVO owner);

    /**
     * 根据组队ID集合查询随机组队信息
     * @param teamIdList 组队ID集合
     * @return
     */
    List<GroupBuyTeam> getRandomTeam(@Param("teamIdList") List<String> teamIdList, @Param("owner") ActivityOwnerVO owner);

    /**
     * 更新拼团组队 - 锁单量-1
     * 退单 - 拼团组队未完成 - 未支付
     * @param groupBuyTeamReq
     * @return
     */
    Integer updateTeamByTeamInCompleteUnPaidRefund(GroupBuyTeam groupBuyTeamReq);

    /**
     * 更新拼团组队 - 锁单量-1，完成量-1
     * 退单 - 拼团组队未完成 - 已支付
     * @param groupBuyTeamReq
     * @return
     */
    Integer updateTeamByTeamInCompletePaidRefund(GroupBuyTeam groupBuyTeamReq);

    /**
     * 更新拼团组队 - 锁单量-1，完成量-1，拼团状态（全部退完为失败，否则为完成 - 存在退单）
     * 退单 - 拼团组队完成 - 已支付
     * @param groupBuyTeamReq
     * @return
     */
    Integer updateTeamByTeamCompletePaidRefund(GroupBuyTeam groupBuyTeamReq);

    /** 将无有效订单且人数归零的拼单中组队置为失败，返回受影响行数。 */
    int failEmptyTeam(GroupBuyTeam team);

    /** 读取数据库当前时间，固定本轮超时扫描范围。 */
    Date getTimeoutScanCutoff();

    /** 按补报截止时间和组队主键读取下一批超时组队。 */
    List<GroupBuyTeam> getTimeoutTeamPage(@Param("cutoff") Date cutoff, @Param("afterDeadline") Date afterDeadline,
                                        @Param("afterTeamId") Long afterTeamId, @Param("limit") int limit);

    /**
     * 将超时且订单已全部退单的拼团组队标记为失败
     * @return 更新行数
     */
    Integer updateTimeoutTeamFail(@Param("timeoutTeamIdList") List<String> timeoutTeamIdList);

    /** 分批查询已到期且没有有效订单的商城组队。 */
    List<GroupBuyTeam> listScopedTeamsReadyToFail(@Param("timeoutTeamIdList") List<String> timeoutTeamIdList);

    /** 将符合超时失败条件的指定商城组队置为失败，返回受影响行数。 */
    int failScopedTimeoutTeam(GroupBuyTeam team);

    /** 原团免拼，保持目标人数和成交价不变。 */
    int completeBySkipping(GroupBuyTeam key);
}
