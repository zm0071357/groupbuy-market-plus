package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.system.adapter.port.SessionPort;
import groupbuy.ops.infrastructure.redis.SaTokenSessionStore;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 将运营会话领域端口适配到 Sa-Token。 */
@Component
public class SaTokenSessionPort implements SessionPort {

    @Resource
    private SaTokenSessionStore store;

    @Override
    public String issue(long userId, long authVersion) {
        return store.issue(userId, authVersion);
    }

    @Override
    public Optional<SessionRef> find(String token) {
        return store.find(token).map(identity -> new SessionRef(identity.userId(), identity.authVersion()));
    }

    @Override
    public void touch(String token) {
        store.touch(token);
    }

    @Override
    public void revoke(String token) {
        store.revoke(token);
    }
}
