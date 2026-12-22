package groupbuy.ops.cases.shop.access;

import groupbuy.ops.domain.shop.access.adapter.repository.ShopAssociationRepository;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.domain.shop.access.adapter.port.ShopAuthorizationPort;
import groupbuy.ops.domain.shop.access.exception.ShopSsoException;
import groupbuy.ops.domain.shop.access.model.valobj.ShopSsoGrant;
import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoMallPort;
import groupbuy.ops.domain.shop.access.adapter.port.ShopSsoTokenPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopWorkspaceSession;
import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.types.common.SanitizedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/** 编排单店跳转、首次关联及每次店铺业务请求的实时授权。 */
@Slf4j
@Service
@MerchantFeatureComponent
public class ShopSsoCaseService {
    private final ShopAuthorizationPort authorization;
    private final ShopSsoMallPort malls;
    private final ShopAssociationRepository shops;
    private final ShopSsoTokenPort tokens;
    private final TransactionTemplate transaction;

    public ShopSsoCaseService(ShopAuthorizationPort authorization, ShopSsoMallPort malls,
                              ShopAssociationRepository shops, ShopSsoTokenPort tokens,
                              PlatformTransactionManager transactionManager) {
        this.authorization = authorization;
        this.malls = malls;
        this.shops = shops;
        this.tokens = tokens;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** 为有效商城登录签发一次性凭证，首次关联延后到凭证成功兑换。 */
    public String launch(String mallId, String operatorId, String mallSessionId, String externalShopId) {
        ShopSsoGrant.requireValidIds(mallId, operatorId, mallSessionId, externalShopId);
        return withinWorkspace(() -> {
            // 商城启用状态已由签发入口的核心鉴权校验。
            ShopAuthorization current = verify(mallId, operatorId, mallSessionId, externalShopId);
            if (current.suspended()) {
                requireAssociatedShop(mallId, externalShopId);
            }
            return tokens.issueLaunch(new ShopSsoGrant(mallId, operatorId, mallSessionId, externalShopId, current));
        });
    }

    /** 核验并消费凭证，首次关联与会话都成功后交付会话凭证。 */
    public Exchange exchange(String launchCode) {
        return withinWorkspace(() -> {
            ShopSsoGrant grant = tokens.findLaunch(launchCode).orElseThrow(ShopSsoException::launchInvalid);
            String mallName = requireMall(grant.mallId());
            ShopAuthorization current = verify(grant.mallId(), grant.operatorId(), grant.mallSessionId(), grant.externalShopId());
            requireUnchanged(grant, current);
            String workspaceToken = tokens.newWorkspaceToken();
            AtomicBoolean tokenMayExist = new AtomicBoolean();
            try {
                return transaction.execute(status -> {
                    if (current.suspended()) {
                        requireAssociatedShop(grant.mallId(), grant.externalShopId());
                    } else {
                        shops.registerIfAbsent(grant.mallId(), grant.externalShopId());
                    }
                    ShopWorkspaceSession session = new ShopWorkspaceSession(grant, mallName, current.shopName());
                    // 写入 Redis 后才提交首次关联。Redis 失败时回滚，数据库提交失败时撤销未交付会话。
                    tokenMayExist.set(true);
                    try {
                        tokens.exchange(launchCode, workspaceToken, session);
                    } catch (ShopSsoException rejected) {
                        // 脚本明确报告凭证失效或目标已被占用，此时没有写入本次会话。
                        tokenMayExist.set(false);
                        throw rejected;
                    }
                    return new Exchange(workspaceToken, session);
                });
            } catch (RuntimeException failure) {
                if (tokenMayExist.get()) {
                    revokeQuietly(workspaceToken);
                }
                throw failure;
            }
        });
    }

    /** 返回已实时核验的店铺归属。读取其他业务数据时，待该查询成功后再续期。 */
    public ShopWorkspaceSession authorize(String workspaceToken, boolean interactive) {
        return withinWorkspace(() -> {
            ShopWorkspaceSession session = tokens.findSession(workspaceToken).orElseThrow(ShopSsoException::sessionInvalid);
            ShopSsoGrant grant = session.grant();
            try {
                String mallName = requireMall(grant.mallId());
                ShopAuthorization current = verify(grant.mallId(), grant.operatorId(), grant.mallSessionId(), grant.externalShopId());
                requireUnchanged(grant, current);
                // 外部核验期间，其他请求可能已撤销会话，或会话可能已到期。
                tokens.findSession(workspaceToken).orElseThrow(ShopSsoException::sessionInvalid);
                if (interactive) {
                    tokens.renew(workspaceToken);
                }
                return new ShopWorkspaceSession(grant, mallName, current.shopName());
            } catch (ShopSsoException failure) {
                if (failure.isAuthorizationRejection()) {
                    revokeQuietly(workspaceToken);
                }
                throw failure;
            }
        });
    }

    /** 只为已通过授权且成功执行的交互请求续期，过期或撤销的凭证不会复活。 */
    public void recordActivity(String workspaceToken, ShopWorkspaceSession session) {
        withinWorkspace(() -> {
            tokens.findSession(workspaceToken).filter(stored -> stored.grant().equals(session.grant()))
                    .ifPresent(stored -> tokens.renew(workspaceToken));
            return null;
        });
    }

    private ShopAuthorization verify(String mallId, String operatorId, String mallSessionId, String externalShopId) {
        ShopAuthorization current;
        try {
            current = authorization.verify(mallId, operatorId, mallSessionId, externalShopId);
        } catch (ShopSsoException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            log.warn("商城授权核验失败 mallId={}", mallId, SanitizedException.forLogging(failure));
            throw ShopSsoException.unavailable();
        }
        if (current == null) {
            throw ShopSsoException.unavailable();
        }
        return current.requireAllowed();
    }

    private String requireMall(String mallId) {
        return malls.findEnabledName(mallId).orElseThrow(ShopSsoException::accessDenied);
    }

    private void requireAssociatedShop(String mallId, String externalShopId) {
        if (!shops.exists(mallId, externalShopId)) {
            throw ShopSsoException.shopSuspended();
        }
    }

    private static void requireUnchanged(ShopSsoGrant grant, ShopAuthorization current) {
        if (!grant.authorization().sameGrant(current)) {
            throw ShopSsoException.authorizationChanged();
        }
    }

    private void revokeQuietly(String workspaceToken) {
        try {
            tokens.revoke(workspaceToken);
        } catch (RuntimeException failure) {
            log.warn("商铺会话撤销未完成，由会话有效期清理", SanitizedException.forLogging(failure));
        }
    }

    private static <T> T withinWorkspace(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (ShopSsoException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            log.error("商铺工作区存储或服务调用失败", SanitizedException.forLogging(failure));
            throw ShopSsoException.workspaceUnavailable();
        }
    }

    /** 本次兑换的会话凭证和可信工作区范围。 */
    public record Exchange(String workspaceToken, ShopWorkspaceSession session) {
        @Override
        public String toString() {
            return "Exchange[mallId=" + session.mallId() + ", merchantId=" + session.merchantId() + "]";
        }
    }
}
