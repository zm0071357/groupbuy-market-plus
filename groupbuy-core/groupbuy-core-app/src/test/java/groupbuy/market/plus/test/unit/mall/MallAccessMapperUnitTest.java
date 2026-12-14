package groupbuy.market.plus.test.unit.mall;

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
        String list = MapperTestSupport.sql(configuration, namespace + "list", Map.of("afterMallId", "", "limit", 20));
        assertTrue(list.contains("select mall_id, name, enabled, null as callback_url from group_buy_mall"));
        assertTrue(list.contains("where mall_id > ? order by mall_id limit ?"));

        MallConnection mall = new MallConnection("mall-a", "试点商城", true, "https://mall.example.com/notify");
        assertEquals("mall-a", configuration.newMetaObject(Map.of("mall", mall)).getValue("mall.mallId"));
        assertEquals(true, configuration.newMetaObject(mall).getValue("enabled"));
    }

    @Test
    public void profileAndEnabledUpdatesTouchDisjointColumns() throws Exception {
        Configuration configuration = MapperTestSupport.parse("mybatis/mapper/mall_access_mapper.xml");
        String namespace = MallAccessDao.class.getName() + ".";
        String profile = MapperTestSupport.sql(configuration, namespace + "updateProfile",
                Map.of("mallId", "mall-a", "name", "试点商城"));
        assertTrue(profile.contains("set name = ? where mall_id = ?"));
        assertFalse(profile.contains("callback_url"));
        assertFalse(profile.contains("enabled"));

        String enabled = MapperTestSupport.sql(configuration, namespace + "updateEnabled", Map.of("mallId", "mall-a", "enabled", false));
        assertTrue(enabled.contains("set enabled = ? where mall_id = ?"));
        assertFalse(enabled.contains("callback_url"));
    }
}
