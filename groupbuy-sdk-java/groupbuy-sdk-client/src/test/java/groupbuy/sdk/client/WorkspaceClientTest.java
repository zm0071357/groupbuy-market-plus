package groupbuy.sdk.client;

import groupbuy.sdk.model.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceClientTest {
    @Test void honorsCreatedAndOpaqueCursor() throws Exception {
        for (String kind : new String[]{"C01", "C01-operations"}) {
            ContractCall sso = new ContractCall(kind);
            Launch launch = sso.api().launch(sso.input(LaunchRequest.class));
            assertEquals(60, launch.getExpiresInSeconds());
            assertFalse(launch.toString().contains("launchCode"));
        }
        ContractCall tags = new ContractCall("C02");
        assertNull(tags.api().listTags(new TagQuery(null, null, 20)).getNextCursor());
        assertThrows(IllegalArgumentException.class, () -> tags.api().listTags(new TagQuery(null, null, 101)));
        assertThrows(IllegalArgumentException.class, () -> tags.api().launch(
                LaunchRequest.builder().operatorId("o").mallSessionId("s").scope("MALL_OPERATIONS").externalShopId("x").build()));
    }
}
