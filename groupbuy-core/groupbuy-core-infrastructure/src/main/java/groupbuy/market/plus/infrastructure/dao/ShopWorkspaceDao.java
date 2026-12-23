package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.ShopWorkspaceRows;
import groupbuy.market.plus.infrastructure.dao.po.OperationsWorkbenchRows;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 读取指定店铺的活动和交易摘要。 */
@Mapper
public interface ShopWorkspaceDao {
    /** 倒序读取实际发布的活动。 */
    List<ShopWorkspaceRows.Activity> activities(@Param("owner") ActivityOwnerVO owner, @Param("offset") long offset,
                                                @Param("limit") int limit);

    /** 读取该店指定活动。 */
    ShopWorkspaceRows.Activity activity(@Param("owner") ActivityOwnerVO owner, @Param("activityId") long activityId);

    /** 读取指定批次活动的商品展示名，调用方确保编号列表非空。 */
    List<ShopWorkspaceRows.Product> products(@Param("owner") ActivityOwnerVO owner, @Param("activityIds") List<Long> activityIds);

    /** 倒序读取该活动的组队摘要。 */
    List<ShopWorkspaceRows.Team> teams(@Param("owner") ActivityOwnerVO owner, @Param("activityId") long activityId,
                                       @Param("offset") long offset, @Param("limit") int limit);

    /** 汇总该店活动的所有组队。 */
    OperationsWorkbenchRows.TeamStatistics teamStatistics(@Param("owner") ActivityOwnerVO owner,
                                                          @Param("activityId") long activityId);

    /** 读取属于目标店铺和活动的组队。 */
    ShopWorkspaceRows.Team team(@Param("owner") ActivityOwnerVO owner, @Param("activityId") long activityId,
                                @Param("teamId") String teamId);

    /** 读取组队订单，只投影商城单号和拼团侧状态。 */
    List<ShopWorkspaceRows.Order> orders(@Param("owner") ActivityOwnerVO owner, @Param("activityId") long activityId,
                                         @Param("teamId") String teamId, @Param("offset") long offset,
                                         @Param("limit") int limit);
}
