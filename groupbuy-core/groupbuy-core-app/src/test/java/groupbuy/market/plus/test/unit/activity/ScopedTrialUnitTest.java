package groupbuy.market.plus.test.unit.activity;

import groupbuy.market.plus.cases.activity.IndexCaseService;
import groupbuy.market.plus.domain.activity.model.entity.IndexTeamEntity;
import groupbuy.market.plus.domain.activity.model.entity.MarketProductEntity;
import groupbuy.market.plus.domain.activity.model.entity.TrialBalanceEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.StatisticsVO;
import groupbuy.market.plus.domain.activity.service.IndexGroupBuyMarketService;
import groupbuy.market.plus.trigger.http.IndexController;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** 覆盖 HTTP 进入试算的商城归属和商品号映射。 */
public class ScopedTrialUnitTest {

    @Test
    public void trialUsesTrustedMallAndReturnsExternalGoodsId() throws Exception {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "merchant-a");
        IndexGroupBuyMarketService service = mock(IndexGroupBuyMarketService.class);
        ActivityVO activity = ActivityVO.builder().activityId(12L).openingEnabled(true)
                .startTime(new Date(0)).endTime(new Date(4_102_444_800_000L))
                .tiers(List.of(new GroupBuyTierVO(1L, 3, new BigDecimal("9.00")))).build();
        when(service.indexMarketTrial(any())).thenReturn(TrialBalanceEntity.builder()
                .goodsId("gbinternal").activityVO(activity).isEnable(true)
                .originalPrice(new BigDecimal("10.00")).payPrice(new BigDecimal("9.00")).build());
        when(service.getStatistics(12L, "gbinternal", owner)).thenReturn(StatisticsVO.builder().build());
        IndexController controller = new IndexController();
        IndexCaseService indexCaseService = new IndexCaseService();
        ReflectionTestUtils.setField(indexCaseService, "indexGroupBuyMarketService", service);
        ReflectionTestUtils.setField(controller, "indexCaseService", indexCaseService);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(post("/index/calc")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"merchantId":"merchant-a","goodsId":"external","userId":"buyer","source":"forged","channel":"forged"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.activityId").value(12))
                .andExpect(jsonPath("$.data.goods.goodsId").value("external"));
        ArgumentCaptor<MarketProductEntity> request = ArgumentCaptor.forClass(MarketProductEntity.class);
        verify(service).indexMarketTrial(request.capture());
        assertEquals(owner, request.getValue().getOwner());
        assertEquals("external", request.getValue().getGoodsId());
        assertEquals(ActivityOwnerVO.OPEN_SOURCE, request.getValue().getSource());
        assertEquals(ActivityOwnerVO.OPEN_CHANNEL, request.getValue().getChannel());
        verify(service).getTeamList(12L, "buyer", "gbinternal", ActivityOwnerVO.OPEN_SOURCE,
                ActivityOwnerVO.OPEN_CHANNEL, 1, 2, owner);
        verify(service).getStatistics(12L, "gbinternal", owner);
    }

    @Test
    public void trialKeepsTeamProgressButHidesPricesWhenBuyerIsIneligible() throws Exception {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "merchant-a");
        IndexGroupBuyMarketService service = mock(IndexGroupBuyMarketService.class);
        when(service.indexMarketTrial(any())).thenReturn(TrialBalanceEntity.builder()
                .goodsId("gbinternal").activityVO(ActivityVO.builder().activityId(12L).build())
                .isEnable(false).originalPrice(new BigDecimal("10.00")).build());
        IndexTeamEntity team = IndexTeamEntity.builder().teamId("team-a").tierId(1L)
                .memberPrice(new BigDecimal("9.00")).targetCount(3).completeCount(1).build();
        when(service.getTeamList(12L, "buyer", "gbinternal", ActivityOwnerVO.OPEN_SOURCE,
                ActivityOwnerVO.OPEN_CHANNEL, 1, 2, owner)).thenReturn(List.of(team));
        when(service.getStatistics(12L, "gbinternal", owner)).thenReturn(StatisticsVO.builder().build());
        IndexCaseService indexCaseService = new IndexCaseService();
        ReflectionTestUtils.setField(indexCaseService, "indexGroupBuyMarketService", service);
        IndexController controller = new IndexController();
        ReflectionTestUtils.setField(controller, "indexCaseService", indexCaseService);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        mvc.perform(post("/index/calc")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content("""
                                {"merchantId":"merchant-a","goodsId":"external","userId":"buyer"}
                                """))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.tiers").isEmpty())
                .andExpect(jsonPath("$.data.teamList[0].teamId").value("team-a"))
                .andExpect(jsonPath("$.data.teamList[0].completeCount").value(1))
                .andExpect(jsonPath("$.data.teamList[0].tierId").doesNotExist())
                .andExpect(jsonPath("$.data.teamList[0].memberPrice").doesNotExist());
        assertEquals(Long.valueOf(1L), team.getTierId());
        assertEquals(new BigDecimal("9.00"), team.getMemberPrice());
    }
}
