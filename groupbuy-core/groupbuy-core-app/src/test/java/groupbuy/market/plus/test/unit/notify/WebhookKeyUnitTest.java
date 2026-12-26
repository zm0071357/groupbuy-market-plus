package groupbuy.market.plus.test.unit.notify;

import groupbuy.market.plus.domain.mall.service.WebhookKeyService;
import groupbuy.market.plus.infrastructure.adapter.repository.WebhookKeyRepositoryImpl;
import groupbuy.market.plus.infrastructure.dao.WebhookKeyDao;
import groupbuy.market.plus.infrastructure.dao.po.WebhookKeyRow;
import groupbuy.market.plus.infrastructure.gateway.WebhookKeyCipher;
import groupbuy.market.plus.test.unit.mapper.MapperTestSupport;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Test;

import java.util.Base64;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class WebhookKeyUnitTest {
    private final WebhookKeyDao dao = mock(WebhookKeyDao.class);
    private final String key = Base64.getEncoder().encodeToString(new byte[32]);
    private final WebhookKeyCipher cipher = new WebhookKeyCipher(key, "{\"a\":\"" + key + "\"}");
    private final WebhookKeyRepositoryImpl repository = new WebhookKeyRepositoryImpl(dao, cipher);
    private final WebhookKeyService service = new WebhookKeyService(repository);

    @Test
    public void generateDoesNotChangeSigningAndOnlyCurrentPendingVersionCanActivate() {
        when(dao.find("a")).thenReturn(new WebhookKeyRow(0, null, null, null));
        when(dao.stage(eq("a"), eq(0), anyString())).thenReturn(1);
        when(dao.audit(anyString(), anyInt(), anyLong(), anyString())).thenReturn(1);
        var issued = service.generate("a", 12L, 0);
        assertEquals(32, Base64.getDecoder().decode(issued.secret()).length);
        assertFalse(issued.toString().contains(issued.secret()));
        var sealed = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(dao).stage(eq("a"), eq(0), sealed.capture());
        assertFalse(sealed.getValue().contains(issued.secret()));
        verify(dao).audit("a", 1, 12L, "GENERATE");
        when(dao.find("a")).thenReturn(new WebhookKeyRow(1, null, null, sealed.getValue()));
        assertTrue(service.status("a").legacy());
        assertTrue(service.status("a").pending());
        assertArrayEquals(new byte[32], repository.signingKey("a"));
        assertThrows(AppException.class, () -> service.activate("a", 12L, 0));
        when(dao.activate("a", 1)).thenReturn(1);
        service.activate("a", 12L, 1);
        verify(dao).audit("a", 2, 12L, "ACTIVATE");
        when(dao.find("a")).thenReturn(new WebhookKeyRow(2, 1, sealed.getValue(), null));
        assertArrayEquals(Base64.getDecoder().decode(issued.secret()), repository.signingKey("a"));
        assertFalse(service.status("a").legacy());
        assertFalse(service.status("a").pending());
        assertThrows(AppException.class, () -> service.activate("a", 12L, 1));
    }

    @Test
    public void noFallbackOnCorruptCiphertextOrWrongMallOrVersion() {
        String sealed = cipher.encrypt("b", 1, new byte[32]);
        when(dao.find("a")).thenReturn(new WebhookKeyRow(2, 1, sealed, null));
        assertThrows(IllegalStateException.class, () -> repository.signingKey("a"));
        assertThrows(IllegalStateException.class, () -> cipher.decrypt("b", 2, sealed));
        assertThrows(IllegalStateException.class, () -> cipher.decrypt("b", 1, "bad"));
        assertThrows(AppException.class, () -> service.status("missing"));
        assertThrows(AppException.class, () -> service.generate("a", 0L, 2));
    }

    @Test
    public void concurrentReplacementCannotOverwriteOrAudit() {
        when(dao.find("a")).thenReturn(new WebhookKeyRow(3, null, null, cipher.encrypt("a", 3, new byte[32])));
        assertEquals("E0061", assertThrows(AppException.class, () -> service.generate("a", 12L, 3)).getCode());
        verify(dao, never()).audit(anyString(), anyInt(), anyLong(), anyString());
    }

    @Test
    public void sqlBindsExternalMallAndRevision() throws Exception {
        var config = MapperTestSupport.parse("mybatis/mapper/webhook_key_mapper.xml");
        for (String action : new String[]{"stage", "activate"}) {
            String sql = MapperTestSupport.sql(config, WebhookKeyDao.class.getName() + "." + action, Map.of());
            assertTrue(sql.contains("mall_id = ? and mall_scope = 'EXTERNAL' and webhook_revision = ?"));
            if (action.equals("activate")) assertTrue(sql.contains("webhook_pending is not null"));
        }
    }

    @Test
    public void missingMasterKeepsLegacyDeliveryButDisablesManagement() {
        var unconfigured = new WebhookKeyRepositoryImpl(dao, new WebhookKeyCipher("", "{\"a\":\"" + key + "\"}"));
        var management = new WebhookKeyService(unconfigured);
        when(dao.find("a")).thenReturn(new WebhookKeyRow(0, null, null, null));
        assertFalse(management.status("a").ready());
        assertTrue(management.status("a").legacy());
        assertArrayEquals(new byte[32], unconfigured.signingKey("a"));
        assertEquals("E0062", assertThrows(AppException.class, () -> management.generate("a", 1L, 0)).getCode());
        assertThrows(IllegalArgumentException.class, () -> new WebhookKeyCipher("bad", ""));
        verify(dao, never()).stage(anyString(), anyInt(), anyString());
    }
}
