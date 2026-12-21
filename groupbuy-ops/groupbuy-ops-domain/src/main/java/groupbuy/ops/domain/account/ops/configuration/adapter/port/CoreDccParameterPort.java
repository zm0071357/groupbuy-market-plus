package groupbuy.ops.domain.account.ops.configuration.adapter.port;

import java.util.List;

/** 读取和修改由拼团核心保存的全局动态参数。 */
public interface CoreDccParameterPort {

    /** 查询参数当前保存值。 */
    List<ParameterVO> listParameters();

    /** 保存指定参数并返回核心确认的值，空字符串可用于清除黑名单。 */
    ParameterVO updateParameter(String key, String value);

    /** 核心返回的动态参数及其字符串值。 */
    record ParameterVO(String key, String value) {}
}
