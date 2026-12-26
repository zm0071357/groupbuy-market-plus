package groupbuy.market.plus.domain.mall.adapter.port;

import groupbuy.market.plus.domain.mall.model.valobj.DeveloperCall;

/** 独立于业务事务的诊断写入，失败不改变支付、锁单或投递结果。 */
public interface DeveloperCallPort {
    void publish(DeveloperCall record);
    int purgeExpired();
}
