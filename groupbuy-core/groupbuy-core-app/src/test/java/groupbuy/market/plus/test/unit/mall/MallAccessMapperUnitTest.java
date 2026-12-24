package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.infrastructure.dao.MallAccessDao;
import groupbuy.market.plus.infrastructure.dao.po.MallConnection;
import groupbuy.market.plus.test.unit.mapper.MapperTestSupport;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MallAccessMapperUnitTest {

    @Test
    public void credentialLookupsSeparateMallIdentityAndEnabledState() throws Exception {
        Configuration configuration = MapperTestSupport.parse("mybatis/mapper/mall_access_mapper.xml");
        String namespace = MallAccessDao.class.getName() + ".";
        String authenticate = MapperTestSupport.sql(configuration, namespace + "findActiveMallIdByCredentialHash",
                Map.of("credentialHash", "hash"));
        assertTrue(authenticate.contains("where credential_hash = ? and enabled = 1"));
        String validCredential = MapperTestSupport.sql(configuration, namespace + "findMallIdByCredentialHash",
                Map.of("credentialHash", "hash"));
        assertTrue(validCredential.contains("where credential_hash = ?"));
        assertFalse(validCredential.contains("enabled"));
        String lockEnabled = MapperTestSupport.sql(configuration, namespace + "lockEnabledMall",
                Map.of("mallId", "mall-a"));
        assertTrue(lockEnabled.contains("select enabled from group_buy_mall where mall_id = ? for share"));
        String list = MapperTestSupport.sql(configuration, namespace + "list", Map.of("afterMallId", "", "limit", 20, "scope", "EXTERNAL"));
        assertTrue(list.contains("select mall_id, name, enabled, callback_url, mall_scope, notify_type, trade_callback_url, mq_exchange, mq_routing_key, owner_account_id from group_buy_mall"));
        assertTrue(list.contains("where mall_scope = ? and mall_id > ? order by mall_id limit ?"));

        MallConnection mall = new MallConnection("mall-a", "试点商城", true, "https://mall.example.com/notify",
                "EXTERNAL", "HTTP", null, null, null, null);
        assertEquals("mall-a", configuration.newMetaObject(Map.of("mall", mall)).getValue("mall.mallId"));
        assertEquals(true, configuration.newMetaObject(mall).getValue("enabled"));
    }

    @Test
    public void externalOnboardingAndTradeRegistrationBindTheirOwnCallbackColumns() throws Exception {
        Configuration configuration = MapperTestSupport.parse("mybatis/mapper/mall_access_mapper.xml");
        String namespace = MallAccessDao.class.getName() + ".";
        MallConnection mall = new MallConnection("mall-a", "试点商城", true, "https://mall.example.com/onboarding",
                "EXTERNAL", "HTTP", "https://mall.example.com/trade", null, null, null);
        Map<String, Object> input = Map.of("mall", mall, "credentialHash", "hash", "onboardingId", "application");

        var onboarding = configuration.getMappedStatement(namespace + "registerOnboarding").getBoundSql(input);
        assertTrue(onboarding.getSql().contains("callback_url"));
        assertFalse(onboarding.getSql().contains("trade_callback_url"));
        assertEquals("mall.callbackUrl", onboarding.getParameterMappings().get(3).getProperty());

        var direct = configuration.getMappedStatement(namespace + "register").getBoundSql(input);
        assertTrue(direct.getSql().contains("trade_callback_url"));
        assertEquals("mall.tradeCallbackUrl", direct.getParameterMappings().get(3).getProperty());
    }

    @Test
    public void profileAndEnabledUpdatesTouchDisjointColumns() throws Exception {
        Configuration configuration = MapperTestSupport.parse("mybatis/mapper/mall_access_mapper.xml");
        String namespace = MallAccessDao.class.getName() + ".";
        String profile = MapperTestSupport.sql(configuration, namespace + "updateProfile",
                Map.of("mallId", "mall-a", "name", "试点商城", "scope", "EXTERNAL"));
        assertTrue(profile.contains("name = ? where mall_id = ? and mall_scope = ?"));
        assertFalse(profile.contains("callback_url"));
        assertFalse(profile.contains("enabled"));

        String enabled = MapperTestSupport.sql(configuration, namespace + "updateEnabled", Map.of("mallId", "mall-a", "enabled", false, "scope", "EXTERNAL"));
        assertTrue(enabled.contains("set enabled = ? where mall_id = ? and mall_scope = ?"));
        assertFalse(enabled.contains("callback_url"));
    }

    @Test
    public void ownerFilteringIsAppliedInTheSameQueryAndUpdate() throws Exception {
        Configuration configuration = MapperTestSupport.parse("mybatis/mapper/mall_access_mapper.xml");
        String namespace = MallAccessDao.class.getName() + ".";
        var owner = Map.of("scope", "INTERNAL", "ownerAccountId", 42L, "afterMallId", "", "limit", 20);
        assertTrue(MapperTestSupport.sql(configuration, namespace + "list", owner)
                .contains("where mall_scope = ? and mall_id > ? and owner_account_id = ? order by mall_id limit ?"));
        var update = Map.of("scope", "INTERNAL", "ownerAccountId", 42L, "mallId", "mall-a", "name", "新名称");
        assertTrue(MapperTestSupport.sql(configuration, namespace + "updateProfile", update)
                .contains("where mall_id = ? and mall_scope = ? and owner_account_id = ?"));
        var notification = Map.of("scope", "INTERNAL", "ownerAccountId", 42L, "mallId", "mall-a",
                "config", new MallNotificationConfigVO("HTTP", "https://mall.example.com/notify", null, null));
        String sql = MapperTestSupport.sql(configuration, namespace + "updateProfile", notification);
        assertTrue(sql.contains("trade_callback_url = ?, notify_type = ?, mq_exchange = ?, mq_routing_key = ?"));
        assertTrue(sql.contains("where mall_id = ? and mall_scope = ? and owner_account_id = ?"));
        assertFalse(sql.contains("name ="));
        assertFalse(sql.contains("enabled ="));
    }
}
