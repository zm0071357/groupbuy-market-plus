package groupbuy.ops.domain.mall.integration.adapter.repository;

import java.util.function.Supplier;

/** 按内部商城的负责人范围核验并串行写入交易之外的商城服务配置。 */
public interface InternalMallServiceConfigurationRepository {
    /** 校验商城存在于当前内部账号允许访问的范围，空负责人表示管理全部内部商城。 */
    void requireInScope(String mallId, Long ownerAccountId);

    /** 授权后持有商城 Bearer 配置行锁，直至接口配置或全局开关提交。 */
    <T> T withLockedConfiguration(String mallId, Long ownerAccountId, Supplier<T> operation);
}
