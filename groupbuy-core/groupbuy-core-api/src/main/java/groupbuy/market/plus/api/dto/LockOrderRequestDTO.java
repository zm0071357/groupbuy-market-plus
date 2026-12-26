package groupbuy.market.plus.api.dto;

import lombok.Data;
import lombok.Getter;
import lombok.Setter;

/**
 * 锁单请求体
 */
@Getter
@Setter
public class LockOrderRequestDTO {
    /** 可选的试算请求编号，仅用于同商城日志关联，不改变锁单意图。 */
    private String trialRequestId;
    /** 订单或组队所属的商城内商家标识。 */
    private String merchantId;

    /** 商城选择 HTTP 开团时必填的 HTTPS 团结果回调地址。 */
    private String teamResultCallbackUrl;


    /**
     * 用户ID
     */
    private String userId;

    /**
     * 组队ID
     */
    private String teamId;

    /** 自选档位团开团时必填，参团时可省略。 */
    private Long tierId;

    /** 历史字段，传 true 时拒绝锁单，免拼须在支付后申请。 */
    private Boolean skipGroup;

    /**
     * 活动ID
     */
    private Long activityId;

    /**
     * 商品ID
     */
    private String goodsId;

    /**
     * 来源
     */
    private String source;

    /**
     * 渠道
     */
    private String channel;

    /**
     * 邀请码
     */
    private String inviteId;

    /**
     * 外部交易单号 - 后续对接蓝兔支付，由蓝兔支付生成的订单号
     */
    private String outTradeNo;

    /** 商城开团可选的通知方式，省略时使用 HTTP。参团沿用开团时的配置。 */
    private NotifyConfig notifyConfig;

    @Data
    public static class NotifyConfig {

        /**
         * 回调类型 1 HTTP、2 MQ
         */
        private Integer notifyType;

        /**
         * 历史交易的 HTTP 成团回调地址。
         */
        private String notifyUrl;

        /**
         * 历史交易的 MQ 成团回调主题。商城 MQ 路由由平台配置。
         */
        private String notifyMQ;

        /**
         * 退单回调主题 - MQ
         */
        private String refundNotifyMQ;

        /**
         * 团长退单补偿回调地址 - HTTP
         */
        private String headerRefundNotifyUrl;

        /**
         * 团长退单补偿回调地址 - MQ
         */
        private String headerRefundNotifyMQ;
    }

    // 兼容配置
    public void setHTTPNotify(String notifyUrl, String headerRefundNotifyUrl) {
        NotifyConfig notifyConfig = new NotifyConfig();
        notifyConfig.setNotifyType(1);
        notifyConfig.setNotifyUrl(notifyUrl);
        notifyConfig.setHeaderRefundNotifyUrl(headerRefundNotifyUrl);
        this.notifyConfig = notifyConfig;
    }

    // 兼容配置
    public void setNotifyMQ() {
        NotifyConfig notifyConfig = new NotifyConfig();
        notifyConfig.setNotifyType(2);
        this.notifyConfig = notifyConfig;
    }

}
