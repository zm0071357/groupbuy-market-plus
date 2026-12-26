package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.trade.adapter.repository.TradeTraceRepository.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/** 查询条件固定在 Mapper 的白名单中。 */
@Mapper
public interface DeveloperTraceDao {
    String resolve(@Param("mall") String mall,@Param("type") String type,@Param("key") String key);
    Team team(@Param("mall") String mall,@Param("team") String team);
    List<Order> orders(@Param("mall") String mall,@Param("team") String team,@Param("key") String key);
    List<Task> tasks(@Param("mall") String mall,@Param("team") String team,@Param("key") String key);
}
