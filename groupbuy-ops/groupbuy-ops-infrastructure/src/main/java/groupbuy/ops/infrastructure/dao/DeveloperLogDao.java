package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.Instant;
import java.util.List;

/** 按授权商城查询脱敏记录，不接收查询 SQL 或外部自定义列名。 */
@Mapper
public interface DeveloperLogDao {
    Instant lastAuthenticatedCall(@Param("mall") String mall,@Param("since") Instant since);
    int insert(@Param("mall") String mall,@Param("result") Result result,@Param("revision") Long revision);
    List<Check> checks(@Param("mall") String mall,@Param("revision") long revision,@Param("since") Instant since);
    List<Call> list(@Param("mall") String mall,@Param("q") Filter query,
                    @Param("team") String teamId,@Param("numbers") List<String> numbers);
}
