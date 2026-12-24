package groupbuy.market.plus.domain.mall.model.valobj;

/** 运营登记的商城交易通知方式及目标。 */
public record MallNotificationConfigVO(String notifyType, String callbackUrl, String mqExchange, String mqRoutingKey) {

    public static final String HTTP = "HTTP";
    public static final String MQ = "MQ";
    public static final String DEFAULT_INTERNAL_MQ_EXCHANGE = "groupbuy.internal.mall.trade";

    /** 登记请求可省略通知配置，包含任一字段时视为尝试设置投递方式。 */
    public boolean isEmpty() {
        return notifyType == null && callbackUrl == null && mqExchange == null && mqRoutingKey == null;
    }

    /** 商城订阅自身全部交易事件的 Topic 绑定，同时用于组队投递快照。 */
    public static String topicBindingKey(String mallId) {
        return "mall." + mallId + ".#";
    }
}
