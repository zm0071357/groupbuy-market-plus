package groupbuy.ops.cases.mall.management;

import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.repository.MallGameplayRepository;
import groupbuy.ops.domain.mall.management.model.valobj.MallGameplay;
import groupbuy.ops.domain.mall.management.model.valobj.MallManagementPermissionEnum;
import groupbuy.ops.types.OpsErrorCodeEnum;
import groupbuy.ops.types.OpsException;
import org.springframework.stereotype.Service;

import java.util.List;

/** 平台运营查询及配置商城可用玩法。 */
@Service
public class MallGameplayCaseService {
    private final ICoreMallManagementPort core;
    private final MallGameplayRepository repository;

    public MallGameplayCaseService(ICoreMallManagementPort core, MallGameplayRepository repository) {
        this.core = core;
        this.repository = repository;
    }

    /** 查询正式商城的可用玩法，尚未配置时默认全开。 */
    public MallGameplayRepository.View read(SessionIdentityVO actor, String mallId) {
        requireManageableMall(actor, mallId);
        return repository.view(mallId);
    }

    /** 保存新的可用玩法，已发布的活动继续沿用原方案。 */
    public MallGameplayRepository.View update(SessionIdentityVO actor, String mallId, List<String> allowedPlayTypes) {
        requireManageableMall(actor, mallId);
        MallGameplay selected = MallGameplay.parse(allowedPlayTypes);
        return repository.change(mallId, selected, actor.id());
    }

    private void requireManageableMall(SessionIdentityVO actor, String mallId) {
        MallManagementPermissionEnum.GAMEPLAY.require(actor);
        if (!core.exists(mallId)) {
            throw new OpsException(OpsErrorCodeEnum.NOT_FOUND);
        }
    }
}
