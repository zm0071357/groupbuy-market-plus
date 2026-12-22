package groupbuy.ops.cases.mall.management;

import groupbuy.ops.cases.IMallManagementCaseService;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.CredentialVO;
import groupbuy.ops.domain.mall.management.adapter.port.ICoreMallManagementPort.MallVO;
import groupbuy.ops.domain.mall.management.model.valobj.MallManagementPermissionEnum;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

/** 校验运营权限并调用核心正式商城管理能力。 */
@Service
public class MallManagementCaseService implements IMallManagementCaseService {
    @Resource
    private ICoreMallManagementPort core;

    @Override
    public List<MallVO> list(SessionIdentityVO actor, String afterMallId, int limit) {
        MallManagementPermissionEnum.LIST.require(actor);
        return core.listMalls(afterMallId, limit);
    }

    @Override
    public CredentialVO register(SessionIdentityVO actor, String mallId, String name) {
        MallManagementPermissionEnum.REGISTER.require(actor);
        return core.registerMall(mallId, name.strip());
    }

    @Override
    public void rename(SessionIdentityVO actor, String mallId, String name) {
        MallManagementPermissionEnum.RENAME.require(actor);
        core.renameMall(mallId, name.strip());
    }

    @Override
    public void setEnabled(SessionIdentityVO actor, String mallId, boolean enabled) {
        MallManagementPermissionEnum.ENABLE.require(actor);
        core.setMallEnabled(mallId, enabled);
    }

    @Override
    public CredentialVO rotateCredential(SessionIdentityVO actor, String mallId) {
        MallManagementPermissionEnum.ROTATE.require(actor);
        return core.rotateMallCredential(mallId);
    }
}
