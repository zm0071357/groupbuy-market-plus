package groupbuy.market.plus.test.unit.mapper;

import groupbuy.market.plus.infrastructure.dao.SkipGroupDao;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertTrue;

/** 核对查询和原子占用共用商城免拼门槛。 */
public class SkipGroupMapperUnitTest {

    @Test
    public void reservationUsesTheSameMallThresholdAsBalance() throws Exception {
        var configuration = MapperTestSupport.parse("mybatis/mapper/skip_group_mapper.xml");
        var scope = Map.of("mallId", "mall-a", "merchantId", "shop-a", "userId", "user-a",
                "source", "web", "channel", "default");
        String prefix = SkipGroupDao.class.getName() + ".";
        String threshold = "coalesce((select required_orders from ops_mall_skip_group_rule where mall_id = ?), 2)";
        String query = MapperTestSupport.sql(configuration, prefix + "getRequiredOrders", scope);
        String reserve = MapperTestSupport.sql(configuration, prefix + "reserve", scope);
        assertTrue(query.contains(threshold));
        assertTrue(reserve.contains("earned_count div " + threshold + " > held_count + used_count"));
    }
}
