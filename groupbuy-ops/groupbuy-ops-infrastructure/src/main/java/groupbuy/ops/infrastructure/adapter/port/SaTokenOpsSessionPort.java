package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import groupbuy.ops.domain.account.ops.adapter.port.IOpsSessionPort;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 将会话存取委托给 Sa-Token，始终按指定令牌操作。 */
@Component("saTokenSessionPort")
public class SaTokenOpsSessionPort implements IOpsSessionPort {

    private static final String SESSION_PLATFORM = "groupbuy.ops.platform";
    private static final String SESSION_VERSION = "groupbuy.ops.authVersion";

    /** 创建独立令牌并保存签发时的会话版本。 */
    @Override
    public String issue(long userId, long authVersion, OpsPlatformEnum platform) {
        StpLogic logic = StpUtil.getStpLogic();
        String token = logic.createLoginSession(userId);
        try {
            logic.getTokenSessionByToken(token, true)
                    .set(SESSION_VERSION, Long.toString(authVersion))
                    .set(SESSION_PLATFORM, platform.name());
        } catch (RuntimeException issueFailure) {
            // 版本写入失败时不返回令牌，尽力清理已创建的会话。
            try {
                logic.logoutByTokenValue(token);
            } catch (RuntimeException cleanupFailure) {
                issueFailure.addSuppressed(cleanupFailure);
            }
            throw issueFailure;
        }
        return token;
    }

    /** 查找未超时的令牌及对应版本，无对应会话时返回空结果。 */
    @Override
    public Optional<OpsSessionRefVO> find(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        StpLogic logic = StpUtil.getStpLogic();
        Object loginId = logic.getLoginIdByToken(token);
        if (loginId == null) {
            return Optional.empty();
        }
        SaSession session = logic.getTokenSessionByToken(token, false);
        if (session == null) {
            return Optional.empty();
        }
        try {
            long userId = Long.parseLong(loginId.toString());
            long authVersion = Long.parseLong(session.getString(SESSION_VERSION));
            String scope = session.getString(SESSION_PLATFORM);
            OpsPlatformEnum platform = scope == null ? OpsPlatformEnum.EXTERNAL : OpsPlatformEnum.valueOf(scope);
            return Optional.of(new OpsSessionRefVO(userId, authVersion, platform));
        } catch (IllegalArgumentException invalidSession) {
            return Optional.empty();
        }
    }

    /** 仅由通过账号和版本校验的用例更新登录活跃时间。 */
    @Override
    public void touch(String token) {
        StpLogic logic = StpUtil.getStpLogic();
        if (logic.isOpenCheckActiveTimeout()) {
            logic.updateLastActiveToNow(token);
        }
    }

    /** 注销指定令牌。 */
    @Override
    public void revoke(String token) {
        StpUtil.logoutByTokenValue(token);
    }
}
