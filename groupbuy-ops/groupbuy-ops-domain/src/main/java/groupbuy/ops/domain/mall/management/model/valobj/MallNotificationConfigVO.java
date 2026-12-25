package groupbuy.ops.domain.mall.management.model.valobj;

import groupbuy.ops.domain.account.ops.model.valobj.OpsPlatformEnum;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;

/** 按商城归属校验运营端允许设置的交易通知通道。 */
public record MallNotificationConfigVO(String notifyType, String callbackUrl, String mqExchange, String mqRoutingKey) {
    public static final String HTTP = "HTTP";
    public static final String MQ = "MQ";

    /** 通知字段全部省略时，资料更新仅修改商城名称。 */
    public boolean isEmpty() {
        return notifyType == null && callbackUrl == null && mqExchange == null && mqRoutingKey == null;
    }

    /** 外部商城的回调继续由原接入流程维护，内部商城保存接入配置时选择通道。 */
    public MallNotificationConfigVO forPlatform(OpsPlatformEnum platform) {
        if (platform == OpsPlatformEnum.EXTERNAL) {
            if ((notifyType != null && !HTTP.equals(notifyType)) || mqExchange != null || mqRoutingKey != null) {
                throw invalid();
            }
            return null;
        }

        if (HTTP.equals(notifyType) && present(callbackUrl) && mqExchange == null && mqRoutingKey == null
                || MQ.equals(notifyType) && callbackUrl == null && mqExchange == null && mqRoutingKey == null) {
            return this;
        }
        throw invalid();
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    private static OpsException invalid() {
        return new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
    }
}
