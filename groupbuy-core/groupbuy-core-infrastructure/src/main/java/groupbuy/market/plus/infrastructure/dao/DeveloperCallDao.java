package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.mall.model.valobj.DeveloperCall;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.Instant;

/** 只存明确列出的脱敏字段。 */
@Mapper
public interface DeveloperCallDao {
    int insert(DeveloperCall record);
    int expire(@Param("cutoff") Instant cutoff);
}
