package groupbuy.ops.domain.mall.management.adapter.port;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.domain.mall.management.model.valobj.MallNotificationConfigVO;
import java.util.List;

/** 按核心的正式商城资料和接入状态处理运营管理。 */
public interface ICoreMallManagementPort {
    /** 按商城 ID 分页，空游标表示从头开始。 */
    List<MallVO> listMalls(OpsPlatformEnum scope, Long ownerAccountId, String afterMallId, int limit);

    /** 查询该平台、负责人范围内的单个商城。 */
    MallVO findMall(OpsPlatformEnum scope, Long ownerAccountId, String mallId);

    /** 直接登记商城并返回首份凭证。 */
    CredentialVO registerMall(OpsPlatformEnum scope, String mallId, String name, Long ownerAccountId, MallNotificationConfigVO notify);

    /** 修改商城名称及当前平台允许维护的通知通道。 */
    void updateMall(OpsPlatformEnum scope, Long ownerAccountId, String mallId, String name, MallNotificationConfigVO notify);

    /** 修改商城交易通知配置，保留名称和启停状态。 */
    void updateMallNotification(OpsPlatformEnum scope, Long ownerAccountId, String mallId, MallNotificationConfigVO notify);

    /** 单独调整商城启停状态。 */
    void setMallEnabled(OpsPlatformEnum scope, String mallId, boolean enabled);

    /** 轮换凭证并返回新凭证。 */
    CredentialVO rotateMallCredential(OpsPlatformEnum scope, String mallId);

    /** 开放平台开发者仅可为自身已授权的体系外商城签发凭证。 */
    default CredentialVO rotateMallCredential(String mallId) {
        return rotateMallCredential(OpsPlatformEnum.EXTERNAL, mallId);
    }

    /** 运营列表所需的商城资料。 */
    record MallVO(String mallId, String name, boolean enabled, OpsPlatformEnum scope, String notifyType,
                  String callbackUrl, String mqExchange, String mqRoutingKey, Long ownerAccountId) {
    }

    /** 当次签发的商城凭证，禁止写入日志。 */
    record CredentialVO(String mallId, String token) {
        @Override
        public String toString() {
            return "CredentialVO[mallId=" + mallId + "]";
        }
    }

    /** 查询体系外商城的签名状态，不含密钥。 */
    WebhookStatusVO webhookStatus(String mallId);

    /** 生成待启用密钥，只有本次响应含明文。 */
    WebhookSecretVO generateWebhook(String mallId, long accountId, int revision);

    /** 仅切换操作者已核实的版本。 */
    void activateWebhook(String mallId, long accountId, int revision);

    record WebhookStatusVO(int revision, Integer activeVersion, boolean pending, boolean legacy, boolean ready, String changedAt) {}

    record WebhookSecretVO(int version, String secret) {
        @Override
        public String toString() {
            return "WebhookSecretVO[version=" + version + "]";
        }
    }
}
