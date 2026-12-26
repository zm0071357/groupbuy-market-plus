package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.domain.mall.adapter.port.DeveloperCallPort;
import groupbuy.market.plus.domain.mall.model.valobj.DeveloperCall;
import groupbuy.market.plus.trigger.http.DeveloperCallCapture;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.api.dto.LockOrderRequestDTO;
import groupbuy.market.plus.api.dto.LockOrderResponseDTO;
import groupbuy.market.plus.api.response.Response;
import org.junit.Test;
import org.springframework.web.bind.annotation.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

public class CallCaptureUnitTest {
    @RestController
    static class Stub {
        @PostMapping("/trade/lock_order")
        Response<LockOrderResponseDTO> lock(@RequestBody LockOrderRequestDTO q) {
            return Response.<LockOrderResponseDTO>builder().code("0000").data(LockOrderResponseDTO.builder()
                    .orderId("P-A").teamId("T-A").build()).build();
        }
    }
    @Test public void capturesOnlyTrustedScopeAndAllowlistedFields() throws Exception {
        var sink = mock(DeveloperCallPort.class);
        var capture = new DeveloperCallCapture(sink);
        var mvc = MockMvcBuilders.standaloneSetup(new Stub()).setControllerAdvice(capture).addInterceptors(capture).build();
        String body = "{\"outTradeNo\":\"A-10\",\"userId\":\"hidden-person\",\"teamResultCallbackUrl\":\"https://private.example\"}";
        mvc.perform(post("/trade/lock_order").contentType("application/json").content(body))
                .andExpect(status().isOk());
        verifyNoInteractions(sink);
        mvc.perform(post("/trade/lock_order").requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE,"mall-a")
                .contentType("application/json").content(body)).andExpect(status().isOk())
                .andExpect(header().exists("X-GroupBuy-Request-Id"));
        var entry = ArgumentCaptor.forClass(DeveloperCall.class);
        verify(sink).publish(entry.capture());
        var log = entry.getValue();
        assertEquals("mall-a",log.mallId());
        assertEquals("A-10",log.outTradeNo());
        assertEquals("P-A",log.orderId());
        assertEquals("T-A",log.teamId());
        assertTrue(log.succeeded());
        assertFalse(log.toString().contains("hidden-person"));
        assertFalse(log.toString().contains("private.example"));
    }
}
