package groupbuy.market.plus.api.dto;

/** 中台运营后台使用的商城接入协议。 */
public final class MallAccessDTO {

    private MallAccessDTO() {
    }

    /** 登记申请。mallId 由运营指定，在中台内唯一。体系内商城须传首任开发者账号 ID。 */
    public record Register(String mallId, String name, String notifyType, String callbackUrl,
                           String mqExchange, String mqRoutingKey, Long ownerAccountId) {
    }

    /** 入驻开通时保存联调地址，未传 mallId 时由平台随机分配十位数字编号。 */
    public record RegisterOnboarding(String mallId, String name, String callbackUrl) {
    }

    /** 配置更新。enabled 为空时拒绝请求。 */
    public record Update(String name, Boolean enabled) {
    }

    /** 修改商城资料。省略投递配置时沿用已有配置。 */
    public record UpdateProfileRequestDTO(String name, String notifyType, String callbackUrl,
                                          String mqExchange, String mqRoutingKey) {
    }

    /** 单独设置内部商城的交易通知方式。 */
    public record UpdateNotificationRequestDTO(String notifyType, String callbackUrl,
                                                String mqExchange, String mqRoutingKey) {
    }

    /** 变更接入启停状态，enabled 必填。 */
    public record UpdateEnabledRequestDTO(Boolean enabled) {
    }

    /** 已接入商城列表使用的基本资料。 */
    public record MallSummary(String mallId, String name, boolean enabled, String scope, String notifyType,
                              String callbackUrl, String mqExchange, String mqRoutingKey, Long ownerAccountId) {
    }

    /** 入驻与商铺入驻联调查询使用的登记资料。 */
    public record Mall(String mallId, String name, boolean enabled, String callbackUrl, String scope,
                       String notifyType, String tradeCallbackUrl, String mqExchange, String mqRoutingKey, Long ownerAccountId) {
    }

    /** 登记或轮换成功时返回 32 字符的凭证明文。重放入驻结果时 token 为空。 */
    public record Credential(String mallId, String token) {

        @Override
        public String toString() {
            return "Credential[mallId=" + mallId + "]";
        }
    }

    /** 操作者取自 OPS 会话，revision 为页面上次读取的版本。 */
    public record WebhookChange(Long accountId, Integer revision) {}

    /** 回调签名状态，不返回密钥内容。 */
    public record WebhookStatus(String mallId, int revision, Integer activeVersion, boolean pending,
                                boolean legacy, boolean ready, String changedAt) {}

    /** 仅本次返回待启用版本的明文。 */
    public record WebhookSecret(String mallId, int version, String secret) {
        @Override
        public String toString() { return "WebhookSecret[mallId=" + mallId + ",version=" + version + "]"; }
    }
}
