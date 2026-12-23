package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.adapter.repository.ShopWorkspaceRepository;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ShopWorkspaceVO;
import groupbuy.market.plus.domain.activity.service.admin.ShopWorkspaceQueryService;
import groupbuy.market.plus.domain.trade.model.valobj.ActivityStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.OrderStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamStatusEnum;
import groupbuy.market.plus.domain.trade.model.valobj.TeamCompletionStatisticsVO;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.trigger.http.ShopWorkspaceQueryController;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证工作区的实际路由、后台鉴权及店铺隔离。 */
public class ShopWorkspaceHttpUnitTest {
    private static final String TOKEN = "test-only-workspace-admin-credential";
    private static final String BASE = "/internal/ops/v1/shop-workspace/malls/mall-a/activities";
    private static final String SHOP_ID = "青禾/一店";
    private static final ActivityOwnerVO OWNER = ActivityOwnerVO.merchant("mall-a", SHOP_ID);
    private static final ShopWorkspaceVO.PageRequest DEFAULT_PAGE = new ShopWorkspaceVO.PageRequest(1, 20);

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private ShopWorkspaceRepository repository;

    @Before
    public void setUp() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        repository = context.getBean(ShopWorkspaceRepository.class);
    }

    @After
    public void closeContext() {
        context.close();
    }

    @Test
    public void rejectsMissingCredentialBeforeQuerying() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
        verifyNoInteractions(repository);
    }

    @Test
    public void paginatesActivityAndKeepsIdentifierAsString() throws Exception {
        var page = new ShopWorkspaceVO.PageRequest(1, 1);
        long longId = 9007199254740995L;
        var record = new ShopWorkspaceVO.ActivityRecord(longId, "青禾活动", ActivityStatusEnum.EFFECTIVE,
                true, Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2020-01-02T00:00:00Z"));
        when(repository.activities(OWNER, page)).thenReturn(List.of(record, record));
        when(repository.products(OWNER, List.of(longId))).thenReturn(Map.of(longId, List.of("春茶")));

        mvc.perform(get(BASE).param("merchantId", SHOP_ID).param("size", "1").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].activityId").value(Long.toString(longId)))
                .andExpect(jsonPath("$.data.items[0].status").value("ENDED"))
                .andExpect(jsonPath("$.data.items[0].startTime").value("2020-01-01T00:00:00Z"))
                .andExpect(jsonPath("$.data.items[0].goodsNames[0]").value("春茶"))
                .andExpect(jsonPath("$.data.hasMore").value(true));
    }

    @Test
    public void checksBothOwnersAndActivityBeforeExposingOrderSummary() throws Exception {
        when(repository.team(OWNER, 101L, "team-1"))
                .thenReturn(new ShopWorkspaceVO.Team("team-1", TeamStatusEnum.COMPLETE, 5, 3, true, 2));
        when(repository.orders(OWNER, 101L, "team-1", DEFAULT_PAGE))
                .thenReturn(List.of(new ShopWorkspaceVO.Order("mall-order-1", OrderStatusEnum.COMPLETE)));

        mvc.perform(get(BASE + "/101/teams/team-1").param("merchantId", SHOP_ID).header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.orders.items[0].outTradeNo").value("mall-order-1"))
                .andExpect(jsonPath("$.data.virtualCompleted").value(true))
                .andExpect(jsonPath("$.data.virtualCompletedCount").value(2))
                .andExpect(jsonPath("$.data.orders.items[0].status").value("COMPLETE"))
                .andExpect(jsonPath("$.data.orders.items[0].userId").doesNotExist());

        for (String forbidden : List.of(BASE + "/100/teams/team-1",
                BASE.replace("mall-a", "mall-b") + "/101/teams/team-1")) {
            mvc.perform(get(forbidden).param("merchantId", SHOP_ID).header("Authorization", "Bearer " + TOKEN))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SHOP_RESOURCE_NOT_FOUND"));
        }
        mvc.perform(get(BASE + "/101/teams/team-1").param("merchantId", "shop-2")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SHOP_RESOURCE_NOT_FOUND"));
    }

    @Test
    public void activityDetailSummarizesTheEntireActivityBeforePaging() throws Exception {
        var record = new ShopWorkspaceVO.ActivityRecord(101L, "青禾活动", ActivityStatusEnum.EFFECTIVE,
                true, Instant.EPOCH, Instant.EPOCH.plusSeconds(600));
        when(repository.activity(OWNER, 101L)).thenReturn(record);
        when(repository.products(OWNER, List.of(101L))).thenReturn(Map.of());
        when(repository.teamStatistics(OWNER, 101L)).thenReturn(new TeamCompletionStatisticsVO(10, 8, 2));

        mvc.perform(get(BASE + "/101").param("merchantId", SHOP_ID).param("page", "2")
                        .header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.teams.page").value(2))
                .andExpect(jsonPath("$.data.teamStatistics.totalTeams").value(10))
                .andExpect(jsonPath("$.data.teamStatistics.completedTeams").value(8))
                .andExpect(jsonPath("$.data.teamStatistics.virtualCompletedTeams").value(2));
    }

    @Test
    public void rejectsInvalidPageSizeBeforeQuerying() throws Exception {
        mvc.perform(get(BASE).param("merchantId", SHOP_ID).param("size", "101").header("Authorization", "Bearer " + TOKEN))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SHOP_SSO_INVALID_REQUEST"));
        verifyNoInteractions(repository);
    }

    @Configuration
    @EnableWebMvc
    static class Config {
        @Bean
        ActivityAdminAuthConfig activityAdminAuthConfig() {
            return new ActivityAdminAuthConfig(TOKEN, new ObjectMapper());
        }

        @Bean
        ShopWorkspaceRepository shopWorkspaceRepository() {
            return mock(ShopWorkspaceRepository.class);
        }

        @Bean
        ShopWorkspaceQueryController shopWorkspaceQueryController(ShopWorkspaceRepository repository) {
            return new ShopWorkspaceQueryController(new ShopWorkspaceQueryService(repository));
        }
    }
}
