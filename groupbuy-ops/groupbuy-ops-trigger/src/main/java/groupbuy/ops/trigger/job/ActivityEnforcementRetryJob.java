package groupbuy.ops.trigger.job;

import groupbuy.ops.cases.activity.enforcement.ActivityEnforcementCaseService;
import org.springframework.scheduling.annotation.Scheduled;

/** 独立于活动开场开关处理已提交的违规下架决定。 */
public class ActivityEnforcementRetryJob {
    private final ActivityEnforcementCaseService service;

    public ActivityEnforcementRetryJob(ActivityEnforcementCaseService service) {
        this.service = service;
    }

    /** 每批只扫描到期任务，领取后由原下架对象和发布编号幂等重试。 */
    @Scheduled(initialDelay = 15000, fixedDelayString = "${groupbuy.ops.activity-enforcement.retry-scan-ms:10000}")
    public void scan() {
        service.retryPending();
    }
}
