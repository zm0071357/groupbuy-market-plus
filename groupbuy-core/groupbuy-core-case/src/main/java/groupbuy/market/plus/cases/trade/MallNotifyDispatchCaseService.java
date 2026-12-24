package groupbuy.market.plus.cases.trade;

import groupbuy.market.plus.cases.IMallNotifyDispatchCaseService;
import groupbuy.market.plus.domain.trade.adapter.port.MallTradeNotificationPort;
import groupbuy.market.plus.domain.trade.adapter.repository.MallTradeNotificationRepository;
import groupbuy.market.plus.domain.trade.model.valobj.MallNotifyCandidateVO;
import groupbuy.market.plus.domain.trade.model.valobj.NotifyTypeEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.stream.Collectors;

/** 按通道轮转商城并提交任务，实际网络投递由有界执行器完成。 */
@Slf4j
@Service
public class MallNotifyDispatchCaseService implements IMallNotifyDispatchCaseService {

    private static final int MALLS_PER_SCAN = 16;
    private static final int HTTP_CANDIDATES_PER_MALL = 3;
    private static final int MQ_CANDIDATES_PER_MALL = 4;

    @Resource
    private MallTradeNotificationRepository repository;
    @Resource
    private MallTradeNotificationPort port;
    @Resource(name = "mallNotifyHttpExecutor")
    private Executor httpExecutor;
    @Resource(name = "mallNotifyMqExecutor")
    private Executor mqExecutor;

    private String httpCursor = "";
    private String mqCursor = "";

    @Override
    public void dispatchHttp() {
        httpCursor = dispatch(NotifyTypeEnum.HTTP, httpExecutor, httpCursor, HTTP_CANDIDATES_PER_MALL);
    }

    @Override
    public void dispatchMq() {
        mqCursor = dispatch(NotifyTypeEnum.MQ, mqExecutor, mqCursor, MQ_CANDIDATES_PER_MALL);
    }

    private String dispatch(NotifyTypeEnum type, Executor executor, String cursor, int perMallLimit) {
        List<String> mallIds = repository.listDispatchMalls(cursor, MALLS_PER_SCAN);
        if (mallIds.isEmpty()) {
            return cursor;
        }
        Map<String, List<MallNotifyCandidateVO>> candidatesByMall = repository.listPending(type, mallIds, perMallLimit)
                .stream().collect(Collectors.groupingBy(MallNotifyCandidateVO::mallId));
        for (String mallId : mallIds) {
            for (MallNotifyCandidateVO candidate : candidatesByMall.getOrDefault(mallId, List.of())) {
                try {
                    executor.execute(() -> deliver(candidate.eventId()));
                    cursor = mallId;
                } catch (RejectedExecutionException saturated) {
                    // 没有空闲线程时任务仍在库中，下一轮从上一个已提交的商城之后开始。
                    return cursor;
                }
            }
            // 没有到期任务的商城也必须越过，否则空页会挡住后面的商城。
            cursor = mallId;
        }
        return cursor;
    }

    private void deliver(String eventId) {
        try {
            port.deliver(eventId);
        } catch (RuntimeException exception) {
            log.error("商城通知执行失败，任务ID：{}", eventId, exception);
        }
    }
}
