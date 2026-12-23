package groupbuy.market.plus.domain.trade.service.task;

import groupbuy.market.plus.domain.activity.model.valobj.ActivityOwnerVO;
import groupbuy.market.plus.domain.trade.adapter.port.MallTradeNotificationPort;
import groupbuy.market.plus.domain.trade.adapter.repository.MallTradeNotificationRepository;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyTaskVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallRefundResultVO;
import groupbuy.market.plus.domain.trade.model.valobj.MallTradeEventVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyConfigVO;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** 记录商城交易通知，处理补偿投递、运营重试及退款结果。 */
@Slf4j
@Service
public class MallTradeNotificationService {

    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final int DISPATCH_BATCH_SIZE = 20;

    @Resource
    private MallTradeNotificationRepository repository;

    @Resource
    private MallTradeNotificationPort port;

    /** 在成团事务内登记可履约通知。 */
    public void enqueueTeamCompleted(ActivityOwnerVO owner, Long activityId, String teamId, List<String> outTradeNos,
                                     NotifyConfigVO target) {
        enqueueTeamResult(owner, activityId, teamId, outTradeNos, target, MallTradeEventVO.Type.TEAM_COMPLETED);
    }

    /** 使用原成团事件编号登记虚拟成团，履约清单只包含真实付款订单。 */
    public void enqueueVirtuallyCompletedTeam(ActivityOwnerVO owner, Long activityId, String teamId,
                                             List<String> outTradeNos, int virtualFilledCount, NotifyConfigVO target) {
        repository.enqueue(new MallTradeEventVO("MALL_TEAM:" + teamId, MallTradeEventVO.Type.TEAM_COMPLETED,
                owner.getMallId(), owner.getMerchantId(), activityId, teamId, null, null, List.copyOf(outTradeNos),
                null, null, "VIRTUAL", outTradeNos.size(), virtualFilledCount), target);
    }

    /** 通知商城关闭虚拟成团后未进入履约清单的单笔锁单。 */
    public void enqueueOrderClose(ActivityOwnerVO owner, Long activityId, String teamId, String orderId,
                                  String outTradeNo, NotifyConfigVO target) {
        repository.enqueue(new MallTradeEventVO("MALL_CLOSE:" + orderId, MallTradeEventVO.Type.ORDER_CLOSE_REQUIRED,
                owner.getMallId(), owner.getMerchantId(), activityId, teamId, orderId, outTradeNo,
                null, null, null, null, null, null), target);
    }

    /** 在超时组队转入失败的事务内登记整团超时通知。 */
    public void enqueueTeamTimeout(ActivityOwnerVO owner, Long activityId, String teamId, List<String> outTradeNos,
                                   NotifyConfigVO target) {
        enqueueTeamResult(owner, activityId, teamId, outTradeNos, target, MallTradeEventVO.Type.TEAM_TIMEOUT);
    }

    private void enqueueTeamResult(ActivityOwnerVO owner, Long activityId, String teamId, List<String> outTradeNos,
                                   NotifyConfigVO target, MallTradeEventVO.Type type) {
        repository.enqueue(new MallTradeEventVO("MALL_TEAM:" + teamId, type, owner.getMallId(), owner.getMerchantId(),
                activityId, teamId, null, null, List.copyOf(outTradeNos), null, null, null, null, null), target);
    }

    /** 分批投递商城通知，每个事件独立处理失败。 */
    public Map<String, Integer> dispatchPending() {
        List<String> eventIds = repository.listPending(DISPATCH_BATCH_SIZE);
        long dispatchDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        int delivered = 0;
        for (String eventId : eventIds) {
            // 一次扫描有时间上限，下次扫描继续，避免慢商家的网络请求长时间占用调度线程。
            if (Thread.currentThread().isInterrupted() || System.nanoTime() - dispatchDeadline >= 0) {
                break;
            }
            try {
                if (port.deliver(eventId)) {
                    delivered++;
                }
            } catch (Exception exception) {
                log.error("商城通知执行失败，任务ID：{}", eventId, exception);
            }
        }
        return Map.of("size", eventIds.size(), "successCount", delivered);
    }

    /** 查询该商城的通知任务及发送状态，最多返回 100 条。 */
    public List<MallNotifyTaskVO> listForMall(String mallId, long afterId, int limit) {
        if (mallId == null || !MALL_ID.matcher(mallId).matches() || afterId < 0 || limit < 1 || limit > 100) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        return repository.listForMall(mallId, afterId, limit);
    }

    /** 将终态失败的商城任务重新放入待发送队列。 */
    public void retry(String mallId, String eventId) {
        if (mallId == null || !MALL_ID.matcher(mallId).matches() || !validIdentifier(eventId, 64)) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        if (!repository.retry(mallId, eventId)) {
            throw failure(ResponseCodeEnum.UPDATE_ZERO);
        }
    }

    /** 回传相同的退款结果幂等成功，归属和退款请求必须同时匹配。 */
    public void reportRefundResult(ActivityOwnerVO owner, String outTradeNo, String refundRequestId,
                                   String status, String outRefundNo, Instant completedAt) {
        if (owner.isLegacy() || !validIdentifier(outTradeNo, 64) || !validIdentifier(refundRequestId, 64)
                || (!"SUCCEEDED".equals(status) && !"FAILED".equals(status))
                || ("SUCCEEDED".equals(status) && (!validIdentifier(outRefundNo, 64) || completedAt == null))
                || ("FAILED".equals(status) && (outRefundNo != null || completedAt != null))
                || (completedAt != null && (completedAt.isBefore(Instant.EPOCH) || completedAt.isAfter(Instant.now())))) {
            throw failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
        }
        MallRefundResultVO result = new MallRefundResultVO(status, outRefundNo,
                completedAt == null ? null : completedAt.truncatedTo(ChronoUnit.MILLIS));
        if (repository.completeRefund(owner, refundRequestId, outTradeNo, result)) {
            return;
        }
        MallRefundResultVO existing = repository.findRefund(owner, outTradeNo, refundRequestId);
        if (existing == null) {
            throw failure(ResponseCodeEnum.E0013);
        }
        if (!existing.equals(result)) {
            log.warn("商城退款结果与已有终态冲突，商城ID：{}，退款请求ID：{}", owner.getMallId(), refundRequestId);
            throw new AppException(ResponseCodeEnum.E0014.getCode(), "退款结果与已有终态冲突");
        }
    }

    /** 按商城订单查询退款状态，尚无退款请求时返回 null。 */
    public MallRefundResultVO getRefundResult(ActivityOwnerVO owner, String outTradeNo) {
        if (owner == null || owner.isLegacy() || !validIdentifier(outTradeNo, 64)) {
            return null;
        }
        return repository.findRefund(owner, outTradeNo, null);
    }

    private boolean validIdentifier(String value, int maxLength) {
        return value != null && !value.isBlank() && value.length() <= maxLength && value.equals(value.strip())
                && value.chars().noneMatch(Character::isISOControl);
    }

    private AppException failure(ResponseCodeEnum code) {
        return new AppException(code.getCode(), code.getInfo());
    }
}
