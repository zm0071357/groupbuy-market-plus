package groupbuy.market.plus.test.unit.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.market.plus.domain.mall.model.valobj.ShopSsoLaunchVO;
import groupbuy.market.plus.domain.mall.service.ShopSsoLaunchService;
import groupbuy.market.plus.domain.trade.model.valobj.MallTradeEventVO;
import groupbuy.market.plus.trigger.http.MallAccessAuthConfig;
import groupbuy.market.plus.trigger.http.ShopSsoLaunchController;
import groupbuy.market.plus.trigger.http.TradeController;
import org.junit.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;

import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 独立于 SDK，以平台 Controller 和事件类型验证双方共享的报文。 */
public class ExternalMallContractUnitTest {
    private final ObjectMapper mapper = new ObjectMapper();

    private byte[] read(String file) throws Exception {
        try (var stream = getClass().getResourceAsStream("/contracts/groupbuy/v1/" + file)) {
            assertNotNull(file, stream);
            return stream.readAllBytes();
        }
    }

    @Test
    public void fixtureInventory() throws Exception {
        var files = mapper.readTree(read("manifest.json")).get("files");
        Set<String> capabilities = new TreeSet<>();
        for (var entry : files) {
            String path = entry.get("file").asText();
            byte[] bytes = read(path);
            assertEquals(path, entry.get("sha256").asText(), HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes)));
            if (path.equals("paths.json")) continue;
            JsonNode sample = mapper.readTree(bytes);
            assertTrue(sample.has("failure"));
            assertTrue(sample.has("response"));
            capabilities.add(sample.get("id").asText());
            if (path.startsWith("notify/")) {
                MallTradeEventVO event = mapper.readValue(sample.get("raw").asText(), MallTradeEventVO.class);
                assertEquals(event.eventId(), sample.get("request").get("eventId").asText());
                assertEquals("success", sample.get("response").asText());
                assertEquals(event.type().name(), sample.get("request").get("type").asText());
            }
        }
        for (int i = 1; i <= 12; i++) assertTrue(capabilities.contains(String.format("C%02d", i)));
        for (int i = 1; i <= 6; i++) assertTrue(capabilities.contains(String.format("S%02d", i)));
    }

    @Test
    public void wireShape() throws Exception {
        JsonNode sso = mapper.readTree(read("client/C01.json"));
        var service = mock(ShopSsoLaunchService.class);
        var url = sso.at("/response/data/launchUrl").textValue();
        when(service.launch(eq("1000000001"), any())).thenReturn(new ShopSsoLaunchVO.Result(201, "0000", "成功",
                new ShopSsoLaunchVO.Launch(url, 60)));
        MockMvcBuilders.standaloneSetup(new ShopSsoLaunchController(service)).build()
                .perform(post(sso.get("path").textValue()).requestAttr(MallAccessAuthConfig.MALL_ID_ATTRIBUTE, "1000000001")
                        .contentType(MediaType.APPLICATION_JSON).content(sso.get("request").toString()))
                .andExpect(status().isCreated()).andExpect(content().json(sso.get("response").toString()));
        var team = mapper.readTree(read("client/C09.json"));
        assertEquals("POST", team.get("method").textValue());
        assertTrue(team.get("request").isNull());
        assertTrue(Arrays.stream(TradeController.class.getMethods()).anyMatch(method ->
                method.isAnnotationPresent(PostMapping.class) && Arrays.asList(method.getAnnotation(PostMapping.class)
                        .value()).contains("/team_progress/{teamId}")));
        assertFalse(mapper.readTree(read("receiver/S05.json")).get("response").has("data"));
    }
}
