package groupbuy.sdk.client;

import groupbuy.sdk.model.*;
import groupbuy.sdk.error.GroupBuyException;
import groupbuy.sdk.client.http.HttpResponse;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrderLifecycleTest {
    @Test void dedicatedTestRouteCannotBecomeAnOpeningTarget() {
        assertThrows(IllegalArgumentException.class, () -> GroupBuyClient.builder()
                .callbackUrl("https://example.test/groupbuy/trade/test-notify"));
    }

    @Test void trialReferenceIsOptionalAndSurvivesLockSnapshot() throws Exception {
        ContractCall call = new ContractCall("C04");
        String ref = "e6cc4c10-d967-47a8-bef2-84251d109a80";
        ((com.fasterxml.jackson.databind.node.ObjectNode)call.sample.get("request")).put("trialRequestId",ref);
        assertEquals("TEAM123",call.api().open(call.input(OpenRequest.class)).getTeamId());
        assertEquals(1,call.calls.get());
    }

    @Test void originalIntentSurvivesDisconnection() throws Exception {
        ContractCall open = new ContractCall("C04");
        open.dropFirst = true;
        assertEquals("TEAM123", open.api().open(open.input(OpenRequest.class)).getTeamId());
        assertEquals(2, open.calls.get());
        ContractCall team = new ContractCall("C04-team");
        assertEquals("TEAM123", team.api().join(team.input(JoinRequest.class)).getTeamId());
        ContractCall invite = new ContractCall("C04-invite");
        assertEquals("TEAM123", invite.api().joinByInvite(invite.input(InviteJoinRequest.class)).getTeamId());
        ContractCall pay = new ContractCall("C05");
        pay.dropFirst = true;
        assertFalse(pay.api().confirmPayment(pay.input(PaymentRequest.class)).getIsComplete());
        assertEquals(2, pay.calls.get());
        assertEquals(4, new ContractCall("C06").api().getOrder(new OrderQuery("qinghe-01", "mall-order-001")).getOrderStatus());
    }

    @Test void unknownWriteIsNotAutomaticallyRetried() throws Exception {
        ContractCall call = new ContractCall("C04");
        call.dropFirst = true;
        GroupBuyException failure = assertThrows(GroupBuyException.class,
                () -> GroupBuyClient.builder().mallId("1000000001").apiKey("test")
                        .platformBaseUrl("https://open.example.com").transport(call).build().open(call.input(OpenRequest.class)));
        assertEquals(GroupBuyException.Outcome.UNKNOWN, failure.getOutcome());
        assertEquals(1, call.calls.get());
        assertEquals("E0051", assertThrows(GroupBuyException.class, () ->
                TrialClientTest.client(req -> new HttpResponse(200, "{\"code\":\"E0051\"}"))
                        .open(call.input(OpenRequest.class))).getCode());
    }
}
