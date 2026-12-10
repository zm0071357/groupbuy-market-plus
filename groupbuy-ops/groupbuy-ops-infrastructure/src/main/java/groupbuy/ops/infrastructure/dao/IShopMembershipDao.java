package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.ShopMembershipPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 商铺与外部账号的权限关系及商铺视图。 */
@Mapper
public interface IShopMembershipDao {

    /** 登记单个商铺授权。 */
    int insert(@Param("shopAccountId") long shopAccountId, @Param("accountId") long accountId,
               @Param("status") String status);

    /** 将初始开户关系置为可用。 */
    int activateInitial(@Param("accountId") long accountId);

    /** 判断账号是否有待确认关系。 */
    boolean hasPendingConfirmation(@Param("accountId") long accountId);

    /** 按授权状态读取账号所拥有的一批商铺。 */
    List<ShopMembershipPO> list(@Param("accountId") long accountId, @Param("status") String status,
                                @Param("after") long after, @Param("limit") int limit);

    /** 按商铺及账号条件读取一项授权。 */
    ShopMembershipPO find(@Param("accountId") long accountId, @Param("shopAccountId") long shopAccountId,
                          @Param("status") String status);

    /** 确认单项待确认授权。 */
    int confirm(@Param("accountId") long accountId, @Param("shopAccountId") long shopAccountId);
}
