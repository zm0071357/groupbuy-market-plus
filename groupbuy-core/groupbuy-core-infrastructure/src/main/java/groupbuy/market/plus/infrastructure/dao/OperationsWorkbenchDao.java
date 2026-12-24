package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.trade.model.valobj.OperationsWorkbenchVO;
import groupbuy.market.plus.infrastructure.dao.po.OperationsWorkbenchRows;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/** 按商城和店铺范围查询运营工作台交易。 */
@Mapper
public interface OperationsWorkbenchDao {

    /** 分页读取订单记录。 */
    List<OperationsWorkbenchRows.Order> orders(@Param("query") OperationsWorkbenchVO.Query query, @Param("now") Instant now);

    /** 分页读取组队记录。 */
    List<OperationsWorkbenchRows.Team> teams(@Param("query") OperationsWorkbenchVO.Query query, @Param("now") Instant now);

    /** 汇总指定范围的组队总数、成团数与虚拟成团数。 */
    OperationsWorkbenchRows.TeamStatistics teamStatistics(@Param("query") OperationsWorkbenchVO.Query query);

    /** 按店铺分组汇总当前在售活动。 */
    List<OperationsWorkbenchRows.Count> activeActivities(@Param("mallId") String mallId,
                                                        @Param("merchantIds") List<String> merchantIds,
                                                        @Param("now") Instant now);

    /** 按店铺分组汇总当前仍能成团的组队。 */
    List<OperationsWorkbenchRows.Count> activeTeams(@Param("mallId") String mallId,
                                                   @Param("merchantIds") List<String> merchantIds,
                                                   @Param("now") Instant now);
}
