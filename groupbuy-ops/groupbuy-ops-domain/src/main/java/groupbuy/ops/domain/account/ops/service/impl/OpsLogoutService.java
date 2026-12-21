package groupbuy.ops.domain.account.ops.service.impl;

import groupbuy.ops.domain.account.ops.adapter.port.IOpsSessionPort;
import groupbuy.ops.domain.account.ops.adapter.repository.IOpsLogoutRepository;
import groupbuy.ops.domain.account.ops.service.IOpsLogoutService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 撤销指定运营会话，撤销成功后为同一个会话记录一次退出审计。 */
@Service
public class OpsLogoutService implements IOpsLogoutService {

    @Resource
    private IOpsLogoutRepository repository;

    @Resource
    private IOpsSessionPort sessions;

    @Override
    public String requestLogout(long actorId, String token) {
        return repository.enqueue(actorId, token, Instant.now());
    }

    @Override
    public Optional<Long> revokePending(String taskId) {
        return repository.findPending(taskId).map(task -> {
            sessions.revoke(task.getToken());
            return task.getActorId();
        });
    }

    @Override
    public void recordCompletion(String taskId) {
        repository.complete(taskId, "LOGOUT", "SUCCESS", Instant.now());
    }

    @Override
    public List<String> findDueTaskIds(Instant now, int limit) {
        return repository.findDueTaskIds(now, limit);
    }

    @Override
    public void postpone(String taskId, Instant nextAttemptAt) {
        repository.postpone(taskId, nextAttemptAt);
    }

    @Override
    public void deleteCompletedBefore(Instant cutoff, int limit) {
        repository.deleteCompletedBefore(cutoff, limit);
    }
}
