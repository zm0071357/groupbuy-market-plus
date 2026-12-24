package groupbuy.market.plus.cases;

/** 分别扫描两种通道的待投递任务。 */
public interface IMallNotifyDispatchCaseService {

    /** 扫描商城 HTTPS 通知。 */
    void dispatchHttp();

    /** 扫描商城 MQ 通知。 */
    void dispatchMq();
}
