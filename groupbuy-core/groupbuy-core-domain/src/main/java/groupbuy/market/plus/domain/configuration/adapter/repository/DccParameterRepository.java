package groupbuy.market.plus.domain.configuration.adapter.repository;

import groupbuy.market.plus.domain.configuration.model.valobj.DccParameter;

/** 动态参数的持久化及刷新通知契约。 */
public interface DccParameterRepository {

    /** 查询已保存的值，尚未初始化时返回 null。 */
    String findValue(DccParameter parameter);

    /** 保存参数，再通知运行实例刷新。 */
    void saveAndRefresh(DccParameter parameter, String value);
}
