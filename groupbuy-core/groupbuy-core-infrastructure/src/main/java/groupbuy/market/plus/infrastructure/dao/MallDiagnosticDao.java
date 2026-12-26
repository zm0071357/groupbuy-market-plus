package groupbuy.market.plus.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 仅操作外部商城的专用测试目标。 */
@Mapper
public interface MallDiagnosticDao {
    String target(@Param("mallId") String mallId);
    int configure(@Param("mallId") String mallId, @Param("url") String url);
}
