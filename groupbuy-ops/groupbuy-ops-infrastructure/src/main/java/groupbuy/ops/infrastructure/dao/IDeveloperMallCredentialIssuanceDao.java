package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 操作数据库中的商城凭证签发预留。 */
@Mapper
public interface IDeveloperMallCredentialIssuanceDao {

    /** 锁定并查询当前有效预留。 */
    String lockActiveAttempt(@Param("mallId") String mallId);

    /** 按数据库时间创建预留。 */
    int reserve(@Param("mallId") String mallId, @Param("attemptId") String attemptId,
                @Param("durationSeconds") int durationSeconds);

    /** 结束仍有效且匹配的签发预留。 */
    int finish(@Param("mallId") String mallId, @Param("attemptId") String attemptId);
}
