package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MallOperationsGatewayResponseTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void operationsAcceptsOnlyAnOperationsGrant() throws Exception {
        var good = mapper.readTree("""
                {"decision":"ALLOWED","permissionVersion":"v1"}
                """);
        var legacyShop = mapper.readTree("""
                {"decision":"ALLOWED","permissionVersion":"v1","permission":"VIEW","shopEligibility":"ACTIVE"}
                """);
        assertEquals("v1", MallShopAuthorizationGateway.operationsDecision(good).requireAllowedVersion());
        var error = assertThrows(ShopSsoException.class,
                () -> MallShopAuthorizationGateway.operationsDecision(legacyShop));
        assertEquals("SHOP_AUTHORIZATION_UNAVAILABLE", error.code());
    }

    @Test
    void shopDirectoryAllowsPartialResultForRequestedPage() throws Exception {
        var data = mapper.readTree("""
                {"items":[{"externalShopId":"shop-a","shopName":"青禾","shopEligibility":"SUSPENDED"}]}
                """);
        var result = MallShopDirectoryGateway.parse(data, Set.of("shop-a", "shop-b"));
        assertEquals(Set.of("shop-a"), result.keySet());
        assertEquals("SUSPENDED", result.get("shop-a").shopEligibility());
    }

    @Test
    void shopDirectoryRejectsUnrequestedOrInvalidRecords() throws Exception {
        var unrequested = mapper.readTree("""
                {"items":[{"externalShopId":"shop-c","shopName":"青禾","shopEligibility":"ACTIVE"}]}
                """);
        var missing = mapper.readTree("""
                {"items":[{"shopName":"青禾","shopEligibility":"ACTIVE"}]}
                """);
        assertThrows(ShopSsoException.class, () -> MallShopDirectoryGateway.parse(unrequested, Set.of("shop-a", "shop-b")));
        assertThrows(ShopSsoException.class, () -> MallShopDirectoryGateway.parse(missing, Set.of("shop-a", "shop-b")));
    }
}
