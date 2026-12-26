package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

/** 使用运营端的真实响应解析逻辑，防止 SDK 和样例相互印证错误。 */
class MallServiceContractTest {
    private final ObjectMapper mapper = new ObjectMapper();

    private JsonNode response(String id) throws Exception {
        try (var input = getClass().getResourceAsStream("/contracts/groupbuy/v1/receiver/" + id + ".json")) {
            assertNotNull(input, id);
            var data = mapper.readTree(input).get("response");
            assertEquals("0000", data.get("code").asText());
            return data;
        }
    }

    @Test
    void decodesStandardResponsesAndRejectsCrossShopData() throws Exception {
        var sku = new MallSkuResponseReader(mapper);
        var directory = response("S02").get("data");
        assertEquals(1, MallShopDirectoryGateway.parse(directory, Set.of("qinghe-01")).size());
        assertThrows(RuntimeException.class, () -> MallShopDirectoryGateway.parse(directory, Set.of("wrong")));
        assertEquals("TEA-001", sku.search(mapper.writeValueAsBytes(response("S03")), 20).items().get(0).skuId());
        assertEquals("ACTIVE", sku.verify(mapper.writeValueAsBytes(response("S04")), List.of("TEA-001")).shopEligibility());
        assertNotNull(MallShopAuthorizationGateway.operationsDecision(response("S01-operations").get("data")));
        assertThrows(RuntimeException.class, () -> MallShopAuthorizationGateway.operationsDecision(response("S01").get("data")));
    }
}
