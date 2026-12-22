package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.account.ops.adapter.repository.ISystemRepository;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.infrastructure.dao.MallGameplayDao;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Function;

/** OPS 和核心的商城活动提交共用商城玩法配置行锁。 */
@Repository
public class MallGameplayRepositoryAdapter implements MallGameplayRepository {
    private final MallGameplayDao dao;
    private final ISystemRepository system;

    public MallGameplayRepositoryAdapter(MallGameplayDao dao, ISystemRepository system) {
        this.dao = dao;
        this.system = system;
    }

    @Override
    public View view(String mallId) {
        var row = dao.view(mallId);
        if (row == null) {
            return new View(MallGameplay.ALL, null);
        }
        Change latest = row.actorId() == null ? null : new Change(row.actorId(), row.changedAt(), row.outcome());
        return new View(new MallGameplay(row.mask()), latest);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public <T> T withCurrent(String mallId, Function<MallGameplay, T> operation) {
        return operation.apply(lock(mallId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public View change(String mallId, MallGameplay gameplay, long actorId) {
        MallGameplay previous = lock(mallId);
        if (!previous.equals(gameplay) && dao.update(mallId, gameplay.mask()) != 1) {
            throw new IllegalStateException("更新商城玩法授权失败");
        }
        system.appendAudit(actorId, "UPDATE_MALL_GAMEPLAY", mallId,
                "成功：" + previous.description() + "→" + gameplay.description());
        return view(mallId);
    }

    private MallGameplay lock(String mallId) {
        dao.ensureExists(mallId);
        Integer mask = dao.lock(mallId);
        if (mask == null) {
            throw new IllegalStateException("未能锁定商城玩法授权");
        }
        return new MallGameplay(mask);
    }
}
