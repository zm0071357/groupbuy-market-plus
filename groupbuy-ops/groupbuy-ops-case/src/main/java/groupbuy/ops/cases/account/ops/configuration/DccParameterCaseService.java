package groupbuy.ops.cases.account.ops.configuration;

import groupbuy.ops.domain.account.ops.configuration.adapter.port.CoreDccParameterPort;
import groupbuy.ops.domain.account.ops.configuration.adapter.port.CoreDccParameterPort.ParameterVO;
import groupbuy.ops.domain.account.ops.configuration.model.valobj.DccPermissionEnum;
import groupbuy.ops.domain.account.ops.adapter.repository.ISystemRepository;
import groupbuy.ops.domain.account.ops.model.valobj.SessionIdentityVO;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/** 编排全局参数的授权查询、更新和审计。 */
@Service
public class DccParameterCaseService {
    private static final Set<String> KEYS = Set.of(
            "downgradeSwitch", "cutRange", "scBlack", "paymentReportWindowSeconds");
    private static final String AUDIT_ACTION = "UPDATE_DCC_PARAMETER";

    private final CoreDccParameterPort core;
    private final ISystemRepository system;

    /** 使用核心参数端口及现有审计仓储。 */
    public DccParameterCaseService(CoreDccParameterPort core, ISystemRepository system) {
        this.core = core;
        this.system = system;
    }

    /** 查询运营账号有权查看的全局参数。 */
    public List<ParameterVO> list(SessionIdentityVO actor) {
        DccPermissionEnum.LIST.require(actor);
        return core.listParameters();
    }

    /** 仅超级管理员可更新，参数值由核心按对应规则校验。 */
    public ParameterVO update(SessionIdentityVO actor, String key, String value) {
        DccPermissionEnum.UPDATE.require(actor);
        if (key == null || !KEYS.contains(key) || value == null) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        // 核心服务独立提交，先记录发起，再按实际结果记录审计。
        system.appendAudit(actor.id(), AUDIT_ACTION, key, "STARTED");
        ParameterVO saved;
        try {
            saved = core.updateParameter(key, value);
        } catch (OpsException failure) {
            auditFailure(actor.id(), key, failure);
            throw failure;
        } catch (RuntimeException failure) {
            throw uncertainWrite(actor.id(), key, failure);
        }
        try {
            system.appendAudit(actor.id(), AUDIT_ACTION, key, "SUCCESS");
        } catch (RuntimeException failure) {
            throw uncertainWrite(actor.id(), key, failure);
        }
        return saved;
    }

    private OpsException uncertainWrite(long actorId, String key, RuntimeException cause) {
        OpsException failure = new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        failure.addSuppressed(cause);
        auditFailure(actorId, key, failure);
        return failure;
    }

    private void auditFailure(long actorId, String key, OpsException failure) {
        String outcome = failure.getError() == OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN ? "UNKNOWN" : "FAILED";
        try {
            system.appendAudit(actorId, AUDIT_ACTION, key, outcome);
        } catch (RuntimeException auditFailure) {
            failure.addSuppressed(auditFailure);
        }
    }
}
