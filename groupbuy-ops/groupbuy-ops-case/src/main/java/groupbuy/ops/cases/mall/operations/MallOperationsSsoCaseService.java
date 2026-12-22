package groupbuy.ops.cases.mall.operations;

import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsAuthorizationPort;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession;
import groupbuy.ops.domain.mall.operations.model.valobj.MallOperationsSession.Grant;
import groupbuy.ops.domain.mall.operations.adapter.port.MallOperationsTokenPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoMallPort;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.types.common.SanitizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.function.Supplier;

/** 按商城级运营授权签发、兑换和实时校验工作区会话。 */
@Slf4j
@Service
@MerchantFeatureComponent
public class MallOperationsSsoCaseService {
    private final MallOperationsAuthorizationPort authorization;
    private final ShopSsoMallPort malls;
    private final MallOperationsTokenPort tokens;

    public MallOperationsSsoCaseService(MallOperationsAuthorizationPort authorization,
                                        ShopSsoMallPort malls, MallOperationsTokenPort tokens) {
        this.authorization = authorization;
        this.malls = malls;
        this.tokens = tokens;
    }

    /** 使用核心已鉴权的商城归属签发短时跳转凭证。 */
    public String launch(String mallId, String operatorId, String mallSessionId) {
        if (mallId == null || !mallId.matches("[a-z0-9][a-z0-9_-]{0,31}")
                || !ShopAuthorization.validValue(operatorId) || !ShopAuthorization.validValue(mallSessionId)) {
            throw ShopSsoException.invalidRequest();
        }
        return withinWorkspace(() -> tokens.issueOperationsLaunch(new Grant(
                mallId, operatorId, mallSessionId, verify(mallId, operatorId, mallSessionId))));
    }

    /** 再次核验商城授权后兑换一张独立于单店授权的运营会话。 */
    public Exchange exchange(String launchCode) {
        return withinWorkspace(() -> {
            Grant grant = tokens.findOperationsLaunch(launchCode).orElseThrow(ShopSsoException::launchInvalid);
            String mallName = requireMall(grant.mallId());
            requireUnchanged(grant);
            String token = tokens.newWorkspaceToken();
            MallOperationsSession session = new MallOperationsSession(grant, mallName);
            tokens.exchangeOperations(launchCode, token, session);
            return new Exchange(token, session);
        });
    }

    /** 从会话确定商城归属，并在每次业务请求前实时核验。 */
    public MallOperationsSession authorize(String token) {
        return withinWorkspace(() -> {
            Grant grant = tokens.findOperationsSession(token).orElseThrow(MallOperationsSsoCaseService::sessionInvalid).grant();
            try {
                String mallName = requireMall(grant.mallId());
                requireUnchanged(grant);
                // 外部核验期间会话也可能过期或被其他请求撤销。
                tokens.findOperationsSession(token).orElseThrow(MallOperationsSsoCaseService::sessionInvalid);
                return new MallOperationsSession(grant, mallName);
            } catch (ShopSsoException failure) {
                if (failure.isAuthorizationRejection()) {
                    revokeQuietly(token);
                }
                throw failure;
            }
        });
    }

    /** 成功处理交互请求后续期，Redis 不会重新建立已经消失的会话。 */
    public void recordActivity(String token) {
        withinWorkspace(() -> {
            tokens.renewOperations(token);
            return null;
        });
    }

    private static ShopSsoException sessionInvalid() {
        return new ShopSsoException(401, "SHOP_SESSION_INVALID", "商城运营会话已失效，请回商城后台重新进入拼团运营");
    }

    private String requireMall(String mallId) {
        return malls.findEnabledName(mallId).orElseThrow(() ->
                new ShopSsoException(403, "SHOP_ACCESS_DENIED", "当前商城无法使用拼团运营工作台"));
    }

    private void requireUnchanged(Grant grant) {
        String version = verify(grant.mallId(), grant.operatorId(), grant.mallSessionId());
        if (!version.equals(grant.permissionVersion())) {
            throw new ShopSsoException(403, "SHOP_AUTHORIZATION_CHANGED", "商城运营授权已变化，请回商城重新进入");
        }
    }

    private String verify(String mallId, String operatorId, String mallSessionId) {
        MallOperationsAuthorizationPort.Decision decision;
        try {
            decision = authorization.verifyOperations(mallId, operatorId, mallSessionId);
        } catch (ShopSsoException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            log.warn("商城运营授权核验失败 mallId={}", mallId, SanitizedException.forLogging(failure));
            throw ShopSsoException.unavailable();
        }
        if (decision == null) {
            throw ShopSsoException.unavailable();
        }
        return decision.requireAllowedVersion();
    }

    private void revokeQuietly(String token) {
        try {
            tokens.revokeOperations(token);
        } catch (RuntimeException failure) {
            log.warn("商城运营会话撤销未完成，由会话有效期清理", SanitizedException.forLogging(failure));
        }
    }

    private static <T> T withinWorkspace(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (ShopSsoException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            log.error("商城运营工作区存储或服务调用失败", SanitizedException.forLogging(failure));
            throw ShopSsoException.workspaceUnavailable();
        }
    }

    /** 兑换成功后返回会话和凭证，日志不输出凭证。 */
    public record Exchange(String workspaceToken, MallOperationsSession session) {
        @Override
        public String toString() {
            return "Exchange[mallId=" + session.mallId() + "]";
        }
    }
}
