package groupbuy.market.plus.test.unit.activity;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.activity.adapter.port.ActivitySkuVerificationPort;
import groupbuy.market.plus.domain.activity.adapter.repository.ActivityAdminRepository;
import groupbuy.market.plus.domain.activity.model.entity.ManagedActivityEntity;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityDraftVO;
import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.activity.model.valobj.GroupBuyTierVO;
import groupbuy.market.plus.domain.activity.model.valobj.VerifiedActivitySkuVO;
import groupbuy.market.plus.domain.activity.service.admin.ActivityAdminService;
import groupbuy.market.plus.trigger.http.ActivityAdminAuthConfig;
import groupbuy.market.plus.trigger.http.ActivityAdminController;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.trigger.http.MallActivityAdminController;
import groupbuy.market.plus.types.exception.AppException;
import org.junit.Before;
import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 验证后台身份校验、预览与发布状态转换。 */
public class ActivityAdminUnitTest {
    private static final String TOKEN = "test-activity-management-bearer-token-123456";
    private static final String BASE = "/admin/group-buy/activities";
    private static final String DRAFT_JSON = """
            {"name":"首发团","goodsId":"9890001","source":"s01","channel":"c01",
             "startTime":"2026-11-18T00:00:00Z","endTime":"2099-01-01T00:00:00Z",
             "validMinutes":30,"userLimit":1,
             "tiers":[{"tierId":2,"targetCount":5,"memberPrice":0.01},
                      {"tierId":1,"targetCount":3,"memberPrice":79,"leaderPrice":1}]}
            """;
    private final ActivityAdminRepository repository = mock(ActivityAdminRepository.class);
    private final ActivitySkuVerificationPort skuVerification = mock(ActivitySkuVerificationPort.class);
    private final ActivityAdminService service = new ActivityAdminService();

    @Before
    public void init() {
        ReflectionTestUtils.setField(service, "repository", repository);
        ReflectionTestUtils.setField(service, "skuVerification", skuVerification);
        when(repository.product(eq(ActivityOwnerVO.LEGACY), any())).thenReturn(new ActivityAdminRepository.Product(
                1L, "9890001", "示例商品", "s01", "c01", new BigDecimal("100")));
    }

    @Test
    public void requiresBackendCredentialAndCalculatesPreview() throws Exception {
        MockMvc mvc = mvc(TOKEN);
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("E0043"));
        mvc("").perform(get(BASE).header("Authorization", "Bearer " + TOKEN)).andExpect(status().isUnauthorized());
        mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(DRAFT_JSON))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.tiers[0].tierId").value(1))
                .andExpect(jsonPath("$.data.tiers[0].leaderPrice").value(75.05))
                .andExpect(jsonPath("$.data.tiers[1].tierId").value(2))
                .andExpect(jsonPath("$.data.tiers[1].leaderPrice").value(0.01));
        verify(repository, never()).create(any(), any());
    }

    @Test
    public void publishesAndAllowsSafeRetry() {
        ActivityDraftVO draft = service.preview(draft());
        when(repository.find(ActivityOwnerVO.LEGACY, 1L)).thenReturn(new ManagedActivityEntity(1L, null, ManagedActivityEntity.State.DRAFT, draft));
        when(repository.publish(ActivityOwnerVO.LEGACY, 1L, draft, null)).thenReturn(100L);
        assertEquals(100L, service.publish(1L));

        when(repository.find(ActivityOwnerVO.LEGACY, 1L)).thenReturn(new ManagedActivityEntity(1L, 100L, ManagedActivityEntity.State.PUBLISHED, draft));
        assertEquals(100L, service.publish(1L));
        verify(repository, times(1)).publish(ActivityOwnerVO.LEGACY, 1L, draft, null);

        when(repository.offline(ActivityOwnerVO.LEGACY, 1L)).thenReturn(true);
        service.offline(1L);
        when(repository.find(ActivityOwnerVO.LEGACY, 1L)).thenReturn(new ManagedActivityEntity(1L, 100L, ManagedActivityEntity.State.OFFLINE, draft));
        assertEquals("E0041", assertThrows(AppException.class, () -> service.publish(1L)).getCode());
    }

    @Test
    public void previewsIndependentSkipPriceAndRejectsInvalidConfiguration() throws Exception {
        MockMvc mvc = mvc(TOKEN);
        String enabled = DRAFT_JSON.replace("\"validMinutes\":30", "\"skipGroupEnabled\":true,\"skipGroupPrice\":75,\"validMinutes\":30");
        mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(enabled))
                .andExpect(jsonPath("$.data.skipGroupPrice").value(75));
        mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(enabled.replace("75", "101")))
                .andExpect(jsonPath("$.code").value("E0044"));
    }

    @Test
    public void allowsOldBringsNewOnTiersButRejectsCombinationWithSkipGroup() throws Exception {
        MockMvc mvc = mvc(TOKEN);
        String legacyOldBringsNew = DRAFT_JSON.replace("\"validMinutes\":30", "\"eligibilityShopId\":\"shop-a\",\"validMinutes\":30");
        mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(legacyOldBringsNew))
                .andExpect(jsonPath("$.data.eligibilityShopId").value("shop-a"))
                .andExpect(jsonPath("$.data.oldBringsNewEnabled").value(true));
        String oldBringsNew = DRAFT_JSON.replace("\"validMinutes\":30", "\"oldBringsNewEnabled\":true,\"validMinutes\":30");
        mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(oldBringsNew))
                .andExpect(jsonPath("$.data.oldBringsNewEnabled").value(true))
                .andExpect(jsonPath("$.data.eligibilityShopId").doesNotExist());
        String explicitlyDisabled = legacyOldBringsNew.replace("\"validMinutes\":30", "\"oldBringsNewEnabled\":false,\"validMinutes\":30");
        mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(explicitlyDisabled))
                .andExpect(jsonPath("$.data.oldBringsNewEnabled").value(false))
                .andExpect(jsonPath("$.data.eligibilityShopId").doesNotExist());
        String withSkip = oldBringsNew.replace("\"validMinutes\":30", "\"skipGroupEnabled\":true,\"skipGroupPrice\":75,\"validMinutes\":30");
        mvc.perform(post(BASE + "/preview").header("Authorization", "Bearer " + TOKEN)
                        .contentType("application/json").content(withSkip))
                .andExpect(jsonPath("$.code").value("E0050"));
    }

    @Test
    public void mallActivityPreviewAndDetailsOnlyUseTheAuthenticatedMerchantScope() throws Exception {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "shop-1");
        ActivityOwnerVO anotherMerchant = ActivityOwnerVO.merchant("mall-a", "shop-2");
        ActivityOwnerVO anotherMall = ActivityOwnerVO.merchant("mall-b", "shop-1");
        when(skuVerification.verifySellableSku(owner, "SKU-1"))
                .thenReturn(new VerifiedActivitySkuVO("示例商品", new BigDecimal("100")));
        when(skuVerification.verifySellableSku(anotherMerchant, "SKU-1"))
                .thenReturn(new VerifiedActivitySkuVO("另一个商家的商品", new BigDecimal("50")));
        when(skuVerification.verifySellableSku(anotherMall, "SKU-1"))
                .thenReturn(new VerifiedActivitySkuVO("另一个商城的商品", new BigDecimal("100")));
        when(repository.find(owner, 99L)).thenReturn(new ManagedActivityEntity(99L, null, ManagedActivityEntity.State.DRAFT, draft()));

        MallActivityAdminController controller = new MallActivityAdminController();
        ReflectionTestUtils.setField(controller, "service", service);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
        String path = "/open/v1/group-buy/merchants/";
        String body = """
                {"name":"普通团","goodsId":"SKU-1","targetCount":3,"memberPrice":79,
                 "startTime":"2026-11-19T00:00:00Z","endTime":"2099-01-01T00:00:00Z"}
                """;
        mvc.perform(post(path + "shop-1/activities/preview").requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content(body))
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.draft.validMinutes").value(30))
                .andExpect(jsonPath("$.data.draft.userLimit").value(1))
                .andExpect(jsonPath("$.data.leaderPrice").value(75.05));
        mvc.perform(post(path + "shop-2/activities/preview").requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .contentType("application/json").content(body))
                .andExpect(jsonPath("$.code").value("E0036"));
        mvc.perform(get(path + "shop-1/activities/99").requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-b"))
                .andExpect(jsonPath("$.code").value("E0039"));
        mvc.perform(get(path + "shop-1/activities/99").requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a"))
                .andExpect(jsonPath("$.code").value("0000"));
        mvc.perform(put(path + "shop-1/activities/99").requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-b")
                        .contentType("application/json").content(body))
                .andExpect(jsonPath("$.code").value("E0041"));
        verify(repository).find(anotherMall, 99L);
        verify(repository).update(eq(anotherMall), eq(99L), any());
        verify(repository, never()).update(eq(owner), eq(99L), any());
    }

    @Test
    public void usesThePublishTimeSkuPriceAndReplaysWithoutReverification() {
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", "shop-1");
        ActivityDraftVO draft = ActivityDraftVO.merchantGroup("普通团", "SKU-1", Instant.now(),
                Instant.now().plusSeconds(3600), 30, 1, 3, new BigDecimal("79"));
        when(repository.find(owner, 25L))
                .thenReturn(new ManagedActivityEntity(25L, null, ManagedActivityEntity.State.DRAFT, draft));
        when(skuVerification.verifySellableSku(owner, "SKU-1"))
                .thenReturn(new VerifiedActivitySkuVO("已复核商品", new BigDecimal("70.00")))
                .thenReturn(new VerifiedActivitySkuVO("已复核商品", new BigDecimal("120")));
        VerifiedActivitySkuVO verified = new VerifiedActivitySkuVO("已复核商品", new BigDecimal("120.00"));
        when(repository.publish(owner, 25L, draft, verified)).thenReturn(25L);

        assertEquals("E0036", assertThrows(AppException.class, () -> service.publish(owner, 25L)).getCode());
        assertEquals(25L, service.publish(owner, 25L));
        when(repository.find(owner, 25L))
                .thenReturn(new ManagedActivityEntity(25L, 25L, ManagedActivityEntity.State.PUBLISHED, draft));
        assertEquals(25L, service.publish(owner, 25L));

        verify(repository).publish(owner, 25L, draft, verified);
        verify(skuVerification, times(2)).verifySellableSku(owner, "SKU-1");
    }

    @Test
    public void independentProductWriteIsUnavailableOnBothMallRoutes() throws Exception {
        MallActivityAdminController controller = new MallActivityAdminController();
        ReflectionTestUtils.setField(controller, "service", service);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();

        for (String path : List.of("/open/v1/group-buy/shop/products/SKU-1",
                "/open/v1/group-buy/merchants/shop-1/products/SKU-1")) {
            mvc.perform(put(path).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                            .param("merchantId", "shop-1").contentType("application/json")
                            .content("""
                                    {"name":"示例商品","originalPrice":100}
                                    """))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    public void shopCatalogAcceptsTheMallShopIdAsAQueryParameter() throws Exception {
        String shopId = "青禾/一店";
        ActivityOwnerVO owner = ActivityOwnerVO.merchant("mall-a", shopId);
        when(repository.find(owner, 99L)).thenReturn(
                new ManagedActivityEntity(99L, null, ManagedActivityEntity.State.DRAFT, draft()));
        MallActivityAdminController controller = new MallActivityAdminController();
        ReflectionTestUtils.setField(controller, "service", service);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();

        mvc.perform(get("/open/v1/group-buy/shop/activities/99")
                        .requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .param("merchantId", shopId))
                .andExpect(jsonPath("$.code").value("0000"));
        verify(repository).find(owner, 99L);
    }

    private MockMvc mvc(String token) {
        ActivityAdminController controller = new ActivityAdminController();
        ReflectionTestUtils.setField(controller, "service", service);
        class Registry extends InterceptorRegistry {
            List<Object> interceptors() { return getInterceptors(); }
        }
        Registry registry = new Registry();
        new ActivityAdminAuthConfig(token, new ObjectMapper()).addInterceptors(registry);
        return MockMvcBuilders.standaloneSetup(controller)
                .addInterceptors(registry.interceptors().stream().map(HandlerInterceptor.class::cast)
                        .toArray(HandlerInterceptor[]::new)).build();
    }

    private ActivityDraftVO draft() {
        return new ActivityDraftVO("首发团", "9890001", "s01", "c01", Instant.now(),
                Instant.now().plusSeconds(3600), 30, 1, List.of(new GroupBuyTierVO(1L, 3, new BigDecimal("79"))), null, null, null);
    }
}
