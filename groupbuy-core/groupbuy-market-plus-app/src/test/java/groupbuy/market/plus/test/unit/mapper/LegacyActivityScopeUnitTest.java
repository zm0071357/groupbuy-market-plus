package groupbuy.market.plus.test.unit.mapper;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.infrastructure.dao.po.SCSkuActivity;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertTrue;

/** 旧入口只能读取历史商城范围内的拼团配置。 */
public class LegacyActivityScopeUnitTest {

    @Test
    public void legacyQueriesRequireLegacyOwnership() throws Exception {
        Configuration configuration = MapperTestSupport.parse(
                "mybatis/mapper/sku_mapper.xml",
                "mybatis/mapper/sc_sku_activity_mapper.xml",
                "mybatis/mapper/activity_mapper.xml");

        assertLegacyScope(configuration, "SkuDao.getSkuByGoodsId", "SKU");
        assertLegacyScope(configuration, "SCSkuActivityDao.getSCSkuActivityByIdWithSC",
                SCSkuActivity.builder().goodsId("SKU").source("open").channel("default").build());
        assertLegacyScope(configuration, "ActivityDao.getActivityById", 1L);
        assertLegacyScope(configuration, "ActivityDao.getManagedOpeningForUpdate", 1L);
    }

    @Test
    public void scopedTrialQueriesRequireMerchantOwnership() throws Exception {
        Configuration configuration = MapperTestSupport.parse(
                "mybatis/mapper/sku_mapper.xml",
                "mybatis/mapper/sc_sku_activity_mapper.xml",
                "mybatis/mapper/activity_mapper.xml");
        var params = Map.of("owner", ActivityOwnerVO.merchant("mall-a", "merchant-a"),
                "goodsId", "SKU", "activityId", 10L, "source", "open", "channel", "default");

        String sku = MapperTestSupport.sql(configuration,
                "groupbuy.market.plus.infrastructure.dao.SkuDao.getScopedSkuByGoodsId", params);
        assertTrue(sku.contains("external_goods_id = ?"));
        assertTrue(sku.contains("mall_id = ? and merchant_id = ?"));
        String mapping = MapperTestSupport.sql(configuration,
                "groupbuy.market.plus.infrastructure.dao.SCSkuActivityDao.getScopedActivityMapping", params);
        assertTrue(mapping.contains("s.external_goods_id = ?"));
        assertTrue(mapping.contains("s.mall_id = ? and s.merchant_id = ?"));
        assertTrue(mapping.contains("m.mall_id = s.mall_id and m.merchant_id = s.merchant_id"));
        String activity = MapperTestSupport.sql(configuration,
                "groupbuy.market.plus.infrastructure.dao.ActivityDao.getScopedActivityById", params);
        assertTrue(activity.contains("mall_id = ? and merchant_id = ?"));
    }

    private void assertLegacyScope(Configuration configuration, String statement, Object param) {
        String sql = MapperTestSupport.sql(configuration,
                "groupbuy.market.plus.infrastructure.dao." + statement, param);
        assertTrue(statement, sql.contains("mall_id = '' and merchant_id = ''"));
    }
}
