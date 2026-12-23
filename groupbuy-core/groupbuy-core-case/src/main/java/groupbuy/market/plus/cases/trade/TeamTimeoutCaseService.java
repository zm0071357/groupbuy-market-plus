package groupbuy.market.plus.cases.trade;

import groupbuy.market.plus.cases.ITeamTimeoutCaseService;
import groupbuy.market.plus.domain.trade.adapter.repository.TradeRepository;
import groupbuy.market.plus.domain.trade.model.valobj.TimeoutOrderVO;
import groupbuy.market.plus.domain.trade.model.valobj.TimeoutTeamVO;
import groupbuy.market.plus.domain.trade.service.invite.InviteService;
import groupbuy.market.plus.domain.trade.service.refund.RefundOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** 协调超时关团、虚拟成团、退单及邀请码失效。 */
@Slf4j
@Service
public class TeamTimeoutCaseService implements ITeamTimeoutCaseService {

    private static final int BATCH_SIZE = 100;
    private static final int PAYMENT_WINDOW_BATCH_SIZE = 500;

    @Resource
    private TradeRepository tradeRepository;

    @Resource
    private RefundOrderService refundOrderService;

    @Resource
    private InviteService inviteService;

    @Override
    public void processTimeoutTeams(BooleanSupplier lockHeld) throws InterruptedException {
        checkExecution(lockHeld);
        Date cutoff = tradeRepository.getTimeoutScanCutoff();
        openPaymentWindows(cutoff, lockHeld);

        TimeoutTeamVO afterTeam = null;
        Map<String, Integer> result = new HashMap<>();
        int failedTeams = 0;
        while (true) {
            checkExecution(lockHeld);
            List<TimeoutTeamVO> teams = tradeRepository.getTimeoutTeamPage(cutoff, afterTeam, BATCH_SIZE);
            if (teams.isEmpty()) {
                break;
            }
            checkExecution(lockHeld);
            List<String> teamIds = teams.stream().map(TimeoutTeamVO::teamId).toList();
            refundOrderService.tryVirtualCompletion(teamIds);
            refundOrders(teamIds, result, lockHeld);
            checkExecution(lockHeld);
            inviteService.inviteExpire(teamIds);
            // 退单和邀请失效完成后，才允许组队进入失败终态并登记商城通知。
            checkExecution(lockHeld);
            failedTeams += refundOrderService.teamTimeoutFail(teamIds);
            afterTeam = teams.get(teams.size() - 1);
        }
        log.info("拼团超时退单任务完成，处理结果：{}，标记失败组队数：{}", result, failedTeams);
    }

    private void openPaymentWindows(Date cutoff, BooleanSupplier lockHeld) throws InterruptedException {
        int opened;
        do {
            checkExecution(lockHeld);
            opened = tradeRepository.openExpiredPaymentWindows(cutoff, PAYMENT_WINDOW_BATCH_SIZE);
        } while (opened == PAYMENT_WINDOW_BATCH_SIZE);
    }

    private void refundOrders(List<String> teamIds, Map<String, Integer> result, BooleanSupplier lockHeld)
            throws InterruptedException {
        long afterOrderId = 0;
        while (true) {
            checkExecution(lockHeld);
            List<TimeoutOrderVO> orders = tradeRepository.getTimeoutOrderPage(teamIds, afterOrderId, BATCH_SIZE);
            if (orders.isEmpty()) {
                return;
            }
            checkExecution(lockHeld);
            refundOrderService.teamTimeoutRefund(orders.stream().map(TimeoutOrderVO::order).toList())
                    .forEach((key, count) -> result.merge(key, count, Integer::sum));
            afterOrderId = orders.get(orders.size() - 1).id();
        }
    }

    private void checkExecution(BooleanSupplier lockHeld) throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("超时退单任务已中断");
        }
        if (!lockHeld.getAsBoolean()) {
            throw new IllegalStateException("超时退单任务已失去执行锁");
        }
    }
}
