package groupbuy.market.plus.domain.configuration.service;

import groupbuy.market.plus.domain.configuration.adapter.repository.DccParameterRepository;
import groupbuy.market.plus.domain.configuration.model.valobj.DccParameter;
import groupbuy.market.plus.domain.configuration.model.valobj.DccParameterVO;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** 提供核心服务全局参数查询和写入，统一所有入口的校验规则。 */
@Service
public class DccParameterManagementService {

    @Resource
    private DccParameterRepository repository;

    /** 查询可管理的参数，尚未保存的参数展示默认值。 */
    public List<DccParameterVO> list() {
        return Arrays.stream(DccParameter.values())
                .map(parameter -> new DccParameterVO(parameter.key(),
                        Objects.requireNonNullElse(repository.findValue(parameter), parameter.defaultValue())))
                .toList();
    }

    /** 校验并保存参数，返回与持久化一致的值。 */
    public DccParameterVO update(String key, String value) {
        DccParameter parameter = DccParameter.forKey(key);
        String normalized = parameter.normalize(value);
        repository.saveAndRefresh(parameter, normalized);
        return new DccParameterVO(parameter.key(), normalized);
    }
}
