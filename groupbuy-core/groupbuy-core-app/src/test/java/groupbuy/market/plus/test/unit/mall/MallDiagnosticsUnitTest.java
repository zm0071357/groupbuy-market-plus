package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.domain.mall.adapter.port.MallDiagnosticPort;
import groupbuy.market.plus.domain.mall.adapter.repository.WebhookKeyRepository;
import groupbuy.market.plus.domain.mall.service.MallDiagnostics;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort;
import groupbuy.market.plus.types.exception.AppException;
import groupbuy.market.plus.infrastructure.gateway.MallWebhookGateway;
import okhttp3.*;
import org.junit.Test;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MallDiagnosticsUnitTest {
    private static final String URL = "https://test.example.com/groupbuy/trade/test-notify";
    private final MallDiagnosticPort port = mock(MallDiagnosticPort.class);
    private final WebhookKeyRepository keys = mock(WebhookKeyRepository.class);
    private final CustomerProfilePort profiles = mock(CustomerProfilePort.class);
    private final MallDiagnostics service = new MallDiagnostics(port,keys,profiles);

    @Test public void profileInspectionReturnsOnlyFieldNamesAndSafeTransportResult() {
        var result = new CustomerProfilePort.ProfileInspection(200,"OK",Optional.of(
                new CustomerProfilePort.CustomerProfile(java.time.Instant.EPOCH,3L,Set.of("private-tag"))));
        when(profiles.inspect("a","person")).thenReturn(result);
        var safe = service.profile("a","person");
        assertEquals(Integer.valueOf(200),safe.httpStatus());
        assertTrue(safe.fields().contains("audienceTagIds"));
        assertFalse(safe.toString().contains("private-tag"));
    }

    @Test public void refusesUnapprovedAndLiveDestinations() {
        assertThrows(AppException.class, () -> service.configure("a",URL));
        assertThrows(AppException.class, () -> service.configure("a","https://test.example.com/groupbuy/trade/notify"));
        when(port.target("a")).thenReturn(URL);
        when(keys.status("a")).thenReturn(new WebhookKeyRepository.Status(1,1,false,false,true,null));
        assertThrows(AppException.class, () -> service.simulate("a","TEAM_SUCCESS"));
        verify(port,never()).dispatch(any(),any(),any());
    }

    @Test public void allScenariosUseOnlySyntheticIdentifiersAndRepeatTheSameEvent() {
        when(port.target("a")).thenReturn(URL);
        when(port.approved("a",URL)).thenReturn(true);
        when(keys.status("a")).thenReturn(new WebhookKeyRepository.Status(1,1,false,false,true,null));
        when(port.dispatch(eq("a"),eq(URL),any())).thenReturn(new MallDiagnosticPort.Delivery(200,"OK"));
        for (String scenario : List.of("TEAM_SUCCESS","TEAM_TIMEOUT","REPEAT_SUCCESS","REPEAT_TIMEOUT",
                "LATE_PAYMENT","LEADER_REFUND","VIRTUAL","AFTER_REFUND","OUT_OF_ORDER")) {
            var steps = service.simulate("a",scenario);
            assertTrue(steps.stream().allMatch(x -> x.event().orders().stream().allMatch(n -> n.startsWith("TEST_"))));
            if (scenario.startsWith("REPEAT")) assertEquals(steps.get(0).event(),steps.get(1).event());
        }
        assertThrows(AppException.class, () -> service.simulate("a","NOT_REAL"));
    }

    @Test public void independentSignatureAndAcknowledgementPreventProductionDelivery() throws Exception {
        byte[] key = new byte[32];
        when(keys.signingKey("a")).thenReturn(key);
        var captured = new AtomicReference<Request>();
        var client = new OkHttpClient.Builder().addInterceptor(chain -> {
            captured.set(chain.request());
            return new Response.Builder().request(chain.request()).code(200).protocol(Protocol.HTTP_1_1)
                    .message("ok").body(ResponseBody.create(MediaType.parse("text/plain"),"success")).build();
        }).build();
        var gateway = new MallWebhookGateway(client,keys,"");
        var result = gateway.sendTest("a","TEST_A",URL,"{}");
        assertEquals("BAD_ACK",result.code());
        var request = captured.get();
        assertEquals("v1",request.header("X-GroupBuy-Test"));
        var mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key,"HmacSHA256"));
        String value = "GROUPBUY_TEST_V1\n"+request.header("X-GroupBuy-Timestamp")+"\n{}";
        assertEquals(HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8))),request.header("X-GroupBuy-Signature"));
        assertFalse(gateway.send("a","MALL_TEAM:1",URL,"{}"));
        assertSame(request,captured.get());
    }
}
