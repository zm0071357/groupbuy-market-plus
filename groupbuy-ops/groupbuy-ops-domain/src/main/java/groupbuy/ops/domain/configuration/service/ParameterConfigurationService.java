package groupbuy.ops.domain.configuration.service;

import groupbuy.ops.domain.configuration.CoreConfigurationPort;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Credential;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Mall;
import groupbuy.ops.domain.configuration.CoreConfigurationPort.Parameter;
import groupbuy.ops.domain.system.SystemRepository;
import groupbuy.ops.types.OpsError;
import groupbuy.ops.types.OpsException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** 核对操作员权限并编排商城接入与全局参数配置。 */
@Service
public class ParameterConfigurationService {

    public static final String MALL_LIST = "config:mall:list";
    public static final String MALL_UPDATE = "config:mall:update";
    public static final String MALL_REGISTER = "config:mall:register";
    public static final String MALL_ENABLE = "config:mall:enable";
    public static final String MALL_ROTATE_CREDENTIAL = "config:mall:rotate-credential";
    public static final String DCC_LIST = "config:dcc:list";
    public static final String DCC_UPDATE = "config:dcc:update";

    private static final Pattern MALL_ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,31}");
    private static final Set<String> DCC_KEYS = Set.of("downgradeSwitch", "cutRange", "scBlack");
    private static final int MAX_PAGE_SIZE = 100;

    private final CoreConfigurationPort configuration;
    private final SystemRepository systemRepository;

    public ParameterConfigurationService(CoreConfigurationPort configuration, SystemRepository systemRepository) {
        this.configuration = configuration;
        this.systemRepository = systemRepository;
    }

    /** 查询商城接入列表，游标为空时从第一条开始。 */
    public List<Mall> listMalls(long actorId, String afterMallId, int limit) {
        requirePermission(actorId, MALL_LIST);
        if (afterMallId == null || limit < 1 || limit > MAX_PAGE_SIZE) {
            throw new OpsException(OpsError.INVALID_PARAMETER);
        }
        if (!afterMallId.isEmpty()) {
            checkMallId(afterMallId);
        }
        return configuration.listMalls(afterMallId, limit);
    }

    /** 登记一个新商城并返回本次签发的凭证。 */
    public Credential registerMall(long actorId, String mallId, String name, String callbackUrl) {
        checkMallId(mallId);
        return write(actorId, MALL_REGISTER, "REGISTER_MALL", mallId,
                () -> configuration.registerMall(mallId, name, callbackUrl));
    }

    /** 更新商城资料，保留商城当前启停状态。 */
    public void updateMallProfile(long actorId, String mallId, String name, String callbackUrl) {
        checkMallId(mallId);
        write(actorId, MALL_UPDATE, "UPDATE_MALL_PROFILE", mallId, () -> {
            configuration.updateMallProfile(mallId, name, callbackUrl);
            return null;
        });
    }

    /** 设置商城启用或停用状态，保留其资料和凭证。 */
    public void setMallEnabled(long actorId, String mallId, boolean enabled) {
        checkMallId(mallId);
        write(actorId, MALL_ENABLE, enabled ? "ENABLE_MALL" : "DISABLE_MALL", mallId, () -> {
            configuration.setMallEnabled(mallId, enabled);
            return null;
        });
    }

    /** 轮换商城接入凭证并返回本次签发的凭证。 */
    public Credential rotateMallCredential(long actorId, String mallId) {
        checkMallId(mallId);
        return write(actorId, MALL_ROTATE_CREDENTIAL, "ROTATE_MALL_CREDENTIAL", mallId,
                () -> configuration.rotateMallCredential(mallId));
    }

    /** 查询核心服务保存的全局参数。 */
    public List<Parameter> listParameters(long actorId) {
        requirePermission(actorId, DCC_LIST);
        return configuration.listParameters();
    }

    /** 保存指定全局参数，参数值由核心服务按该项规则校验。 */
    public Parameter updateParameter(long actorId, String key, String value) {
        if (key == null || !DCC_KEYS.contains(key) || value == null) {
            throw new OpsException(OpsError.INVALID_PARAMETER);
        }
        return write(actorId, DCC_UPDATE, "UPDATE_DCC_PARAMETER", key,
                () -> configuration.updateParameter(key, value));
    }

    private <T> T write(long actorId, String permission, String action, String target, Supplier<T> operation) {
        requirePermission(actorId, permission);

        // 两套服务各自提交事务，先留下操作记录再调用核心服务。
        systemRepository.appendAudit(actorId, action, target, "STARTED");
        T result;
        try {
            result = operation.get();
        } catch (OpsException failure) {
            recordFailure(actorId, action, target, failure);
            throw failure;
        } catch (RuntimeException failure) {
            throw uncertainWrite(actorId, action, target);
        }

        try {
            systemRepository.appendAudit(actorId, action, target, "SUCCESS");
        } catch (RuntimeException failure) {
            throw uncertainWrite(actorId, action, target);
        }
        return result;
    }

    private OpsException uncertainWrite(long actorId, String action, String target) {
        OpsException failure = new OpsException(OpsError.CORE_WRITE_UNCERTAIN);
        recordFailure(actorId, action, target, failure);
        return failure;
    }

    private void recordFailure(long actorId, String action, String target, OpsException failure) {
        String outcome = failure.getError() == OpsError.CORE_WRITE_UNCERTAIN ? "UNKNOWN" : "FAILED";
        try {
            systemRepository.appendAudit(actorId, action, target, outcome);
        } catch (RuntimeException auditFailure) {
            // 保留原操作错误及已提交的 STARTED 记录，交由运营人员核对。
            failure.addSuppressed(auditFailure);
        }
    }

    private void requirePermission(long actorId, String code) {
        if (systemRepository.permissions(actorId).stream().noneMatch(grant -> code.equals(grant.code()))) {
            throw new OpsException(OpsError.FORBIDDEN);
        }
    }

    private void checkMallId(String mallId) {
        if (mallId == null || !MALL_ID.matcher(mallId).matches()) {
            throw new OpsException(OpsError.INVALID_PARAMETER);
        }
    }
}
