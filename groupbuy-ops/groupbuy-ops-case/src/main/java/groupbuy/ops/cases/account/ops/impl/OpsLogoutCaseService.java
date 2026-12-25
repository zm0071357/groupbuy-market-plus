package groupbuy.ops.cases.account.ops.impl;

import groupbuy.ops.cases.account.ops.IOpsLogoutCaseService;
import groupbuy.ops.domain.account.ops.service.IOpsLogoutService;
import groupbuy.ops.types.common.SanitizedException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** 编排运营退出及失败恢复，应用接口和后台任务共用同一条处理路径。 */
@Slf4j
@Service
public class OpsLogoutCaseService implements IOpsLogoutCaseService {

    private static final Duration RETRY_DELAY = Duration.ofSeconds(30);
    private static final Duration COMPLETED_RETENTION = Duration.ofDays(1);
    private static final int BATCH_SIZE = 32;

    @Resource
    private IOpsLogoutService service;

    /** 提交持久化任务，撤销成功后返回，审计故障仍由该任务补记。 */
    @Override
    public void logout(String token, long actorId) {
        execute(service.requestLogout(actorId, token));
    }

    /** 重试一批任务，并清理已超过去重窗口的完成记录。 */
    @Override
    public void retryDue() {
        Instant now = Instant.now();
        for (String taskId : service.findDueTaskIds(now, BATCH_SIZE)) {
            try {
                execute(taskId);
            } catch (RuntimeException failure) {
                // execute 已记录故障并尝试延期，继续处理本批其他会话。
            }
        }
        service.deleteCompletedBefore(now.minus(COMPLETED_RETENTION), BATCH_SIZE);
    }

    private void execute(String taskId) {
        Optional<Long> actorId;
        try {
            actorId = service.revokePending(taskId);
        } catch (RuntimeException failure) {
            retry(taskId, null, "撤销会话", failure);
            throw failure;
        }
        if (actorId.isEmpty()) {
            return;
        }

        try {
            service.recordCompletion(taskId);
        } catch (RuntimeException failure) {
            // 会话已经撤销，审计故障不改变退出结果。
            retry(taskId, actorId.get(), "完成审计", failure);
        }
    }

    private void retry(String taskId, Long actorId, String phase, RuntimeException failure) {
        log.warn("运营退出任务待重试 taskId={} actorId={} 阶段={}",
                taskId, actorId, phase, SanitizedException.forLogging(failure));
        try {
            service.postpone(taskId, Instant.now().plus(RETRY_DELAY));
        } catch (RuntimeException postponeFailure) {
            // 延期写入失败时，原任务仍可被下一轮扫描重试。
            log.warn("运营退出任务延期失败 taskId={}", taskId, SanitizedException.forLogging(postponeFailure));
        }
    }
}
