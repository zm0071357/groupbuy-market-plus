package groupbuy.ops.trigger.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.cases.activity.daily.ShopDailyCaseService;
import groupbuy.ops.cases.shop.access.ShopSsoCaseService;
import groupbuy.ops.domain.activity.daily.model.entity.ShopDailyActivity;
import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.trigger.http.exception.ShopSsoExceptionAdvice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ShopDailyActivityControllerTest {
    private static final String TOKEN = "a".repeat(43);
    private static final String BASE = "/workspace/api/v1/shop/daily-activities";
    private final ShopDailyCaseService service = mock(ShopDailyCaseService.class);
    private final ShopSsoCaseService authentication = mock(ShopSsoCaseService.class);
    private final ShopWorkspaceSession session = mock(ShopWorkspaceSession.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + TOKEN);
        when(authentication.authorize(TOKEN, false)).thenReturn(session);
        mvc = MockMvcBuilders.standaloneSetup(new ShopDailyActivityController(authentication, service, request))
                .setControllerAdvice(new ShopSsoExceptionAdvice()).build();
    }

    @Test
    void passesOnlySessionScopeToSkuSearchAndBindsQueryParameters() throws Exception {
        when(service.search(session, "茶", "next", 10)).thenReturn(new ShopSkuPort.Page(List.of(), null));
        mvc.perform(get(BASE + "/skus").param("keyword", "茶").param("cursor", "next").param("limit", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isArray());
        verify(service).search(session, "茶", "next", 10);
    }

    @Test
    void acceptsMoreThanFiftyTagsInAnActivityRequest() throws Exception {
        var ids = IntStream.range(0, 60).mapToObj(index -> "tag-" + index).sorted().toList();
        var encodedIds = new ObjectMapper().writeValueAsString(ids);
        when(service.create(eq(session), any())).thenAnswer(call -> new ShopDailyActivity("id", "mall", "merchant",
                "external", 1, ShopDailyActivity.Status.DRAFT, call.getArgument(1), "双罐",
                new BigDecimal("100.00"), null, null, null, null));

        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                {"skuId":"sku","name":"茶","playType":"ORDINARY","startTime":"2027-02-01T10:00:00Z",
                "endTime":"2027-02-02T10:00:00Z","validMinutes":60,"userLimit":3,
                "tiers":[{"targetCount":2,"memberPrice":"79.00"}],
                "requiredAudienceTagIds":%s,"audienceTagMatchMode":"ALL"}
                """.formatted(encodedIds)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiredAudienceTagIds.length()").value(60))
                .andExpect(jsonPath("$.data.audienceTagMatchMode").value("ALL"));
        var input = ArgumentCaptor.forClass(ShopDailyActivity.Spec.class);
        verify(service).create(eq(session), input.capture());
        assertEquals(ids, input.getValue().requiredAudienceTagIds());
    }

    @Test
    void acceptsDecimalStringsAndRetainsTheirPrecisionWhenSaving() throws Exception {
        var created = new ShopDailyActivity("id", "mall", "merchant", "external", 1,
                ShopDailyActivity.Status.DRAFT, new ShopDailyActivity.Spec("sku", "茶", "ORDINARY",
                Instant.parse("2027-02-01T10:00:00Z"), Instant.parse("2027-02-02T10:00:00Z"), 60, 3,
                List.of(new ShopDailyActivity.Tier(2, new BigDecimal("79.00"), null)), null),
                "双罐", new BigDecimal("100.00"), null, null, null, null);
        when(service.create(eq(session), any())).thenReturn(created);
        mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
                {"skuId":"sku","name":"茶","playType":"ORDINARY","startTime":"2027-02-01T10:00:00Z",
                "endTime":"2027-02-02T10:00:00Z","validMinutes":60,"userLimit":3,
                "tiers":[{"targetCount":2,"memberPrice":"79.00"}]}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("DRAFT"));
        var input = ArgumentCaptor.forClass(ShopDailyActivity.Spec.class);
        verify(service).create(eq(session), input.capture());
        assertEquals(new BigDecimal("79.00"), input.getValue().tiers().get(0).memberPrice());
        verify(authentication).recordActivity(TOKEN, session);
    }
}
