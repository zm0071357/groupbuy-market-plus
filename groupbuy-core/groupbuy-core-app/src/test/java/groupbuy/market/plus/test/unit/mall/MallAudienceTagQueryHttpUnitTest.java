package groupbuy.market.plus.test.unit.mall;

import groupbuy.market.plus.domain.mall.adapter.port.MallAudienceTagQueryPort;
import groupbuy.market.plus.domain.mall.adapter.port.MallAudienceTagQueryPort.Page;
import groupbuy.market.plus.domain.mall.adapter.port.MallAudienceTagQueryPort.Tag;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.trigger.http.MallAudienceTagQueryController;
import org.junit.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证开放标签列表使用认证商城、保留状态并校验分页。 */
public class MallAudienceTagQueryHttpUnitTest {
    private static final String PATH = "/open/v1/group-buy/audience-tags";
    private final MallAudienceTagQueryPort tags = mock(MallAudienceTagQueryPort.class);
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(new MallAudienceTagQueryController(tags)).build();

    @Test
    public void usesAuthenticatedMallAndPreservesDisabledTags() throws Exception {
        when(tags.find("mall-a", "会员", "1", 20))
                .thenReturn(Optional.of(new Page(List.of(new Tag("gold", "会员", false, true)), "2")));
        mvc.perform(get(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .param("mallId", "mall-b").param("keyword", "会员").param("cursor", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0000"))
                .andExpect(jsonPath("$.data.items[0].tagId").value("gold"))
                .andExpect(jsonPath("$.data.items[0].enabled").value(false))
                .andExpect(jsonPath("$.data.nextCursor").value("2"));
    }

    @Test
    public void rejectsInvalidPagesBeforeQuerying() throws Exception {
        for (String limit : List.of("0", "101", "bad")) {
            mvc.perform(get(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a").param("limit", limit))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get(PATH).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "mall-a")
                        .param("cursor", "9999999999999999999"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(tags);
    }
}
