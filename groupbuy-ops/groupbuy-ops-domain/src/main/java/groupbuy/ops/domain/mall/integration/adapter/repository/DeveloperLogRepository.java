package groupbuy.ops.domain.mall.integration.adapter.repository;

import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import java.util.List;

/** 每项查询都按当前授权商城隔离，日志不承担业务状态的权威性。 */
public interface DeveloperLogRepository {
    List<Check> checks(String mallId,long revision);
    void record(String mallId,Result result,Long revision);
    List<Call> list(String mallId,Filter filter,String resolvedTeamId,List<String> numbers);
}
