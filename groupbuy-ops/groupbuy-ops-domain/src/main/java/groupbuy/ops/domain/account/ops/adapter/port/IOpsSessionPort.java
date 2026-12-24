package groupbuy.ops.domain.account.ops.adapter.port;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import java.util.Optional;

/** 运营账号会话端口，隔离认证设施和令牌的实际存储。 */
public interface IOpsSessionPort {

    /** 签发携带账号 ID 和会话版本的令牌。 */
    String issue(long userId, long authVersion, OpsPlatformEnum platform);

    /** 查找尚未过期的令牌，不改变空闲期。 */
    Optional<OpsSessionRefVO> find(String token);

    /** 校验会话成功后更新空闲期。 */
    void touch(String token);

    /** 撤销单个会话，已不存在时可以安全重试。 */
    void revoke(String token);

    /** 会话只记录账号 ID 和签发时的版本。 */
    record OpsSessionRefVO(long userId, long authVersion, OpsPlatformEnum platform) {
        public OpsSessionRefVO(long userId, long authVersion) {
            this(userId, authVersion, OpsPlatformEnum.EXTERNAL);
        }
    }
}
