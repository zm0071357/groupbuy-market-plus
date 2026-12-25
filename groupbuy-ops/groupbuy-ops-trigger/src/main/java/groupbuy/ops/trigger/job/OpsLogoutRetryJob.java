package groupbuy.ops.trigger.job;

import groupbuy.ops.cases.account.ops.IOpsLogoutCaseService;
import groupbuy.ops.types.common.SanitizedException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;

/** 定期推进待撤销的运营会话和待补记的退出审计。 */
@Slf4j
public class OpsLogoutRetryJob {

    @Resource
    private IOpsLogoutCaseService logout;

    /** 每次执行有限批次，故障由下一轮扫描恢复。 */
    @Scheduled(fixedDelayString = "${groupbuy.ops.logout.retry-scan-interval:PT10S}")
    public void retry() {
        try {
            logout.retryDue();
        } catch (RuntimeException failure) {
            log.warn("扫描运营退出任务失败", SanitizedException.forLogging(failure));
        }
    }
}
