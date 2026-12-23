package groupbuy.market.plus.domain.trade.adapter.port;

/** 查询平台为各接入商城配置的 MQ 通知目标。 */
public interface MallMqRoutePort {

    /** 使用鉴权后的商城编号查询，未开通 MQ 通知时返回空。 */
    Route findMallRoute(String mallId);

    /** 商城交易结果通知使用的交换机和路由键。 */
    record Route(String exchange, String routingKey) {}
}
