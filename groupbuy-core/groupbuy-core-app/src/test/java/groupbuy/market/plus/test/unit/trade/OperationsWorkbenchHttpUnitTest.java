package groupbuy.market.plus.test.unit.trade;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.trade.adapter.repository.OperationsWorkbenchRepository;
import groupbuy.market.plus.domain.trade.model.valobj.OperationsWorkbenchVO;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.service.OperationsWorkbenchQueryService;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.trigger.http.OperationsWorkbenchController;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class OperationsWorkbenchHttpUnitTest {
    private static final String TOKEN = "test-only-workbench-admin-credential";
    private static final String BASE = "/internal/ops/v1/operations/mall-a";
    private static final Instant OLD = Instant.parse("2024-01-01T00:00:00Z");
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private OperationsWorkbenchRepository repository;

    @Before
    public void initialize() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        repository = context.getBean(OperationsWorkbenchRepository.class);
    }

    @After
    public void close() {
        context.close();
    }

    @Test
    public void workbenchEndpointsRequireTrustedAdminCredential() throws Exception {
        mvc.perform(get(BASE + "/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/teams")).andExpect(status().isUnauthorized());
        mvc.perform(post(BASE + "/shop-counts").contentType(MediaType.APPLICATION_JSON).content("[\"shop-1\"]")).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    public void exactOrderLookupCanReachOlderOrdersWithoutLeakingConsumerFields() throws Exception {
        when(repository.orders(any(), any())).thenReturn(List.of(new OperationsWorkbenchVO.Order(
                "Old-order", "shop-1", 9007199254740995L, "春茶", "team-1", new BigDecimal("89.90"), OLD,
                OrderStatusEnum.COMPLETE, OperationsWorkbenchVO.TeamState.EXPIRED)));
        mvc.perform(get(BASE + "/orders").param("merchantId", "shop-1").param("outTradeNo", "Old-order")
                        .param("from", "2025-01-01T00:00:00Z").param("to", "2025-01-02T00:00:00Z")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].activityId").value("9007199254740995"))
                .andExpect(jsonPath("$.data.items[0].lockedAt").value(OLD.toString()))
                .andExpect(jsonPath("$.data.items[0].status").value("COMPLETE"))
                .andExpect(jsonPath("$.data.items[0].teamStatus").value("EXPIRED"))
                .andExpect(jsonPath("$.data.items[0].userId").doesNotExist());

        var query = ArgumentCaptor.forClass(OperationsWorkbenchVO.Query.class);
        verify(repository).orders(query.capture(), any());
        assertEquals("mall-a", query.getValue().mallId());
        assertEquals("shop-1", query.getValue().merchantId());
        assertEquals("Old-order", query.getValue().outTradeNo());
        assertNull(query.getValue().from());
        assertNull(query.getValue().to());
    }

    @Test
    public void teamDrilldownHasNoDefaultDateWindowAndBrowsingUsesSevenDays() throws Exception {
        mvc.perform(get(BASE + "/teams").param("teamId", "team-1").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk());
        var detail = ArgumentCaptor.forClass(OperationsWorkbenchVO.Query.class);
        verify(repository).teams(detail.capture(), any());
        assertEquals("team-1", detail.getValue().teamId());
        assertNull(detail.getValue().from());

        mvc.perform(get(BASE + "/orders").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk());
        var list = ArgumentCaptor.forClass(OperationsWorkbenchVO.Query.class);
        verify(repository).orders(list.capture(), any());
        assertEquals(Duration.ofDays(7), Duration.between(list.getValue().from(), list.getValue().to()));
    }

    @Test
    public void mallTeamStatisticsUsesMerchantAndDateRangeWithoutStatusOrPagination() throws Exception {
        when(repository.teamStatistics(any())).thenReturn(new TeamCompletionStatisticsVO(10, 8, 2));

        mvc.perform(get(BASE + "/team-statistics").param("merchantId", "shop-1")
                        .param("from", "2026-12-21T00:00:00Z").param("to", "2026-12-23T00:00:00Z")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalTeams").value(10))
                .andExpect(jsonPath("$.data.completedTeams").value(8))
                .andExpect(jsonPath("$.data.virtualCompletedTeams").value(2));

        var captured = ArgumentCaptor.forClass(OperationsWorkbenchVO.Query.class);
        verify(repository).teamStatistics(captured.capture());
        assertEquals("mall-a", captured.getValue().mallId());
        assertEquals("shop-1", captured.getValue().merchantId());
        assertEquals(Instant.parse("2026-12-21T00:00:00Z"), captured.getValue().from());
        assertEquals(Instant.parse("2026-12-23T00:00:00Z"), captured.getValue().to());
        assertNull(captured.getValue().status());
    }

    @Test
    public void storefrontCountAcceptsTheBoundedCurrentPageAndRejectsInvalidScopes() throws Exception {
        mvc.perform(post(BASE + "/shop-counts").contentType(MediaType.APPLICATION_JSON)
                        .content("[\"青禾,店/一\",\"shop-2\",\"青禾,店/一\"]")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk());
        verify(repository).shopCounts(org.mockito.ArgumentMatchers.eq("mall-a"),
                org.mockito.ArgumentMatchers.eq(List.of("青禾,店/一", "shop-2")), any());

        mvc.perform(get(BASE + "/orders").param("merchantId", " wrong shop")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isBadRequest());
        verify(repository, org.mockito.Mockito.never()).orders(any(), any());
    }

    @Configuration
    @EnableWebMvc
    static class Config {
        @Bean
        ActivityAdminAuthConfig adminAuth() {
            return new ActivityAdminAuthConfig(TOKEN, new ObjectMapper());
        }

        @Bean
        OperationsWorkbenchRepository repository() {
            return mock(OperationsWorkbenchRepository.class);
        }

        @Bean
        OperationsWorkbenchController controller(OperationsWorkbenchRepository repository) {
            return new OperationsWorkbenchController(new OperationsWorkbenchQueryService(repository));
        }
    }
}
