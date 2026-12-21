package groupbuy.market.plus.test.unit.mapper;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertTrue;

/** 确认店铺日常活动发布记录的所有操作都携带商城、店铺与活动编号。 */
public class ShopDailyPublicationMapperUnitTest {
    @Test
    public void usesOwnedIdForAllReadsAndWrites() throws Exception {
        var config = MapperTestSupport.parse("mybatis/mapper/shop_daily_publication_mapper.xml");
        var params = Map.of("owner", ActivityOwnerVO.merchant("mall-a", "shop-1"), "dailyId", "daily-1",
                "activityId", 123L, "request", "{\"price\":79}");
        String namespace = "groupbuy.market.plus.infrastructure.dao.ShopDailyPublicationDao.";
        for (String method : List.of("lock", "findActivityId", "record", "stop")) {
            assertTrue(MapperTestSupport.sql(config, namespace + method, params)
                    .contains("mall_id = ? and merchant_id = ? and daily_id = ?"));
        }
        assertTrue(MapperTestSupport.sql(config, namespace + "lock", params).contains("for update"));
        assertTrue(MapperTestSupport.sql(config, namespace + "record", params)
                .contains("activity_id is null and stopped = 0"));
        assertTrue(MapperTestSupport.sql(config, namespace + "reserve", params)
                .contains("(mall_id, merchant_id, daily_id)"));
    }
}
