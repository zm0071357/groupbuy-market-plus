package groupbuy.market.plus.cases.trade;

import groupbuy.market.plus.cases.ITeamTimeoutCaseService;
import groupbuy.market.plus.domain.trade.service.invite.InviteService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Map;

/** 协调超时退单、邀请失效和组队失败。 */
@Slf4j
@Service
public class TeamTimeoutCaseService implements ITeamTimeoutCaseService {

    @Resource
    private RefundOrderService refundOrderService;

    @Resource
    private InviteService inviteService;

    @Override
    public void processTimeoutTeams() throws Exception {
        Map<String, Integer> resultMap = refundOrderService.teamTimeoutRefund();
        inviteService.inviteExpire();
        // 退单和邀请失效都依赖组队仍处于拼单中，最后再标记组队失败。
        Integer failTeamCount = refundOrderService.teamTimeoutFail();
        log.info("定时任务 - 执行拼团超时进行退单任务完成，result：{}，标记失败组队数：{}", resultMap, failTeamCount);
    }
}
