package groupbuy.market.plus.domain.mall.adapter.repository;

import groupbuy.market.plus.domain.mall.model.entity.MallConnectionEntity;
import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.domain.mall.model.valobj.MallScope;

import java.util.List;

/** 保存商城配置和凭证摘要，按启用状态解析接入身份。 */
public interface MallAccessRepository {

    /** 登记商城并保存首个凭证摘要。 */
    void register(MallConnectionEntity mall, String credentialHash);

    /** 按入驻申请登记，商城或申请唯一约束冲突时返回 false。 */
    boolean registerOnboarding(MallConnectionEntity mall, String credentialHash, String onboardingId);

    /** 根据入驻申请标识查找已登记商城。 */
    MallConnectionEntity findByOnboardingId(String onboardingId);

    /** 查询当前登记的商城资料。 */
    MallConnectionEntity findByMallId(String mallId);

    /** 按商城 ID 正序查询，游标为空字符串时从头开始。 */
    List<MallConnectionEntity> list(MallScope scope, Long ownerAccountId, String afterMallId, int limit);

    /** 更新商城配置，记录不存在时返回 false。 */
    boolean update(MallScope scope, Long ownerAccountId, String mallId, String name, boolean enabled);

    /** 更新提交的商城名称或通知配置，空字段保留对应资料。 */
    boolean updateProfile(MallScope scope, Long ownerAccountId, String mallId, String name, MallNotificationConfigVO notificationConfig);

    /** 更新商城接入状态。 */
    boolean updateEnabled(MallScope scope, Long ownerAccountId, String mallId, boolean enabled);

    /** 替换凭证摘要，记录不存在时返回 false。 */
    boolean rotateCredential(MallScope scope, Long ownerAccountId, String mallId, String credentialHash);

    /** 返回凭证摘要匹配的商城 ID，供在途订单使用。 */
    String findMallIdByCredentialHash(String credentialHash);

    /** 仅返回启用且凭证摘要匹配的商城 ID。 */
    String findActiveMallIdByCredentialHash(String credentialHash);
}
