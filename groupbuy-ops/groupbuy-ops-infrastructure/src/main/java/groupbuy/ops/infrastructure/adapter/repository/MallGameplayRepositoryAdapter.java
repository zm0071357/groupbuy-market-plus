package groupbuy.ops.infrastructure.adapter.repository;

import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.infrastructure.dao.MallGameplayDao;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Function;
import java.util.function.Supplier;

/** OPS 和核心使用同一商城配置行协调活动提交。 */
@Repository
public class MallGameplayRepositoryAdapter implements MallGameplayRepository {
    private final MallGameplayDao dao;

    public MallGameplayRepositoryAdapter(MallGameplayDao dao) {
        this.dao = dao;
    }

    @Override
    public MallGameplay effective(String mallId) {
        return effective(mallId, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public <T> T withCurrent(String mallId, Function<MallGameplay, T> operation) {
        dao.ensureExists(mallId);
        return operation.apply(effective(mallId, true));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public <T> T withMallPolicyLock(String mallId, Supplier<T> operation) {
        dao.ensureExists(mallId);
        return operation.get();
    }

    private MallGameplay effective(String mallId, boolean lock) {
        MallActivityPolicy selection = dao.activityPolicy(mallId, lock);
        if (selection == null) {
            selection = MallActivityPolicy.DEFAULT;
        }
        MallGameplay gameplay = MallGameplay.ALL.withMallSelection(selection.playMask(), selection.discountMask());
        return Boolean.TRUE.equals(dao.skipGroupEnabled(mallId, lock)) ? gameplay : gameplay.withoutSkipGroup();
    }
}
