package groupbuy.market.plus.api.dto;

/** 支付后免拼协议，商城身份由服务端认证确定。 */
public final class SkipGroupDTO {
    private SkipGroupDTO() {}

    /** 商城确认当前用户身份后提交原交易单号。 */
    public record Request(String merchantId, String userId, String outTradeNo) {}

    /** 免拼成功及原请求重放均返回原团编号和结算状态。 */
    public record Result(String teamId, int orderStatus) {}

    /** 关闭免拼时仍展示累计进度。 */
    public record Balance(boolean enabled, int threshold, long available, long ordersUntilNext) {}
}
