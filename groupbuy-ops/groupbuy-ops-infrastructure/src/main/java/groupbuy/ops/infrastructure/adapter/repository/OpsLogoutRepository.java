package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.ops.adapter.repository.IOpsLogoutRepository;
import groupbuy.ops.domain.account.ops.model.entity.OpsLogoutTaskEntity;
import groupbuy.ops.infrastructure.dao.IOpsLogoutTaskDao;
import groupbuy.ops.infrastructure.dao.IOpsSystemDao;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** 保存退出任务，并在单个数据库事务中提交审计和任务完成状态。 */
@Repository
public class OpsLogoutRepository implements IOpsLogoutRepository {

    @Resource
    private IOpsLogoutTaskDao dao;

    @Resource
    private IOpsSystemDao auditDao;

    @Resource
    private OpsLogoutTokenCipher tokenCipher;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String enqueue(long actorId, String token, Instant nextAttemptAt) {
        String taskId = tokenCipher.taskId(token);
        byte[] ciphertext = tokenCipher.encrypt(taskId, actorId, token);
        try {
            requireOne(dao.insert(taskId, actorId, ciphertext, nextAttemptAt));
        } catch (DuplicateKeyException alreadyQueued) {
            // 只有任务主键的唯一约束。重复请求继续处理已有任务，并保留原密文与计划时间。
        }
        return taskId;
    }

    @Override
    public Optional<OpsLogoutTaskEntity> findPending(String taskId) {
        return Optional.ofNullable(dao.findPending(taskId)).map(row ->
                new OpsLogoutTaskEntity(row.actorId(), tokenCipher.decrypt(taskId, row.actorId(), row.tokenCiphertext())));
    }

    @Override
    public List<String> findDueTaskIds(Instant now, int limit) {
        return dao.findDueTaskIds(now, limit);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void complete(String taskId, String action, String outcome, Instant now) {
        Long actorId = dao.lockPendingActor(taskId);
        if (actorId == null) {
            return;
        }
        requireOne(auditDao.appendAudit(actorId, action, Long.toString(actorId), outcome));
        requireOne(dao.finish(taskId, now));
    }

    @Override
    public void postpone(String taskId, Instant nextAttemptAt) {
        dao.postpone(taskId, nextAttemptAt);
    }

    @Override
    public void deleteCompletedBefore(Instant cutoff, int limit) {
        List<String> expired = dao.findCompletedBefore(cutoff, limit);
        if (!expired.isEmpty()) {
            dao.deleteCompletedBefore(expired, cutoff);
        }
    }

    private static void requireOne(int affected) {
        if (affected != 1) {
            throw new IllegalStateException("退出任务写入影响行数不符预期");
        }
    }
}
