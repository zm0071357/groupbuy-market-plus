package groupbuy.sdk.client;

import groupbuy.sdk.model.*;
import groupbuy.sdk.error.GroupBuyException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AfterSaleAndTeamTest {
    @Test void refundAndTeamContracts() throws Exception {
        ContractCall refund = new ContractCall("C07");
        assertEquals("success", refund.api().refund(refund.input(RefundRequest.class)).getRefundCode());
        ContractCall report = new ContractCall("C08");
        report.dropFirst = true;
        report.api().reportRefund(report.input(RefundReport.class));
        assertEquals(2, report.calls.get());
        assertEquals(2,new ContractCall("C09").api().getTeam(new TeamQuery("qinghe-01","TEAM123")).getTargetCount());
        ContractCall invite = new ContractCall("C10");
        assertEquals("user-1001", invite.api().createInvite(invite.input(InviteRequest.class)).getInviteUserId());
        assertEquals(1L,new ContractCall("C11").api().getSkipBalance(new BalanceQuery("user-1001")).getAvailable());
        ContractCall skip = new ContractCall("C12");
        skip.dropFirst = true;
        assertThrows(GroupBuyException.class, () -> skip.api().useSkip(skip.input(SkipRequest.class)));
        assertEquals(1,skip.calls.get());
        assertEquals(4,skip.api().useSkip(skip.input(SkipRequest.class)).getOrderStatus());
    }
}
