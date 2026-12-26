package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.port.DeveloperCorePort;
import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.LOGS;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class DeveloperLogCaseTest {
    private final DeveloperMallService access = mock(DeveloperMallService.class);
    private final DeveloperCorePort core = mock(DeveloperCorePort.class);
    private final DeveloperLogRepository repo = mock(DeveloperLogRepository.class);
    private final DeveloperLogCase service = new DeveloperLogCase(access,core,repo,30);

    @Test void requiresCurrentMallPermissionBeforeLookup() {
        doThrow(new MerchantException(MerchantErrorCodeEnum.FORBIDDEN)).when(access).requirePermission("a",1,LOGS);
        assertThrows(MerchantException.class, () -> service.trace(1,"a","TEAM_ID","other",0,30));
        assertThrows(MerchantException.class, () -> service.calls(1,"a","API",null,null,null,null,null,0,30,1));
        verifyNoInteractions(core,repo);
    }

    @Test void resolvesAliasesAndUsesExclusiveCursor() {
        when(core.trace("a","ORDER_ID","p")).thenReturn(new Snapshot(new Team("t",1,2,2,2,false,null,null,null),
                List.of(new Order("M","p",4,null,null,null)),List.of(),false));
        var call = new Call(77L,"API","LOCK","req",null,false,true,"0000",200,10,null,"M","p","t",null,Instant.now());
        when(repo.list(eq("a"),any(),eq("t"),eq(List.of("M")))).thenReturn(List.of(call,call));
        assertEquals("77",service.trace(1,"a","ORDER_ID","p",0,1).calls().nextBefore());
        assertThrows(MerchantException.class, () -> service.trace(1,"a","OTHER","x",0,20));
        assertThrows(MerchantException.class, () -> service.calls(1,"a","API",null,null,null,null,null,0,101,10));
        assertThrows(MerchantException.class, () -> service.calls(1,"a","RAW",null,null,null,null,null,0,20,1));
    }
}
