package groupbuy.ops.api.account.ops.configuration;

import groupbuy.ops.api.response.Response;
import groupbuy.ops.api.account.ops.OpsAuthApi;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

/** 运营工作台的全局 DCC 查询和保存接口。 */
@RequestMapping(OpsDccParameterApi.BASE)
public interface OpsDccParameterApi {
    String BASE = OpsAuthApi.API_BASE + "/config/dcc";

    /** 查询参数及其当前保存值。 */
    @GetMapping
    Response<List<ParameterResponseDTO>> list();

    /** 保存指定参数并触发核心服务刷新。 */
    @PutMapping("/{key}")
    Response<ParameterResponseDTO> update(
            @PathVariable("key") @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9]{0,63}") String key,
            @Valid @RequestBody UpdateParameterRequestDTO request);

    /** 参数受各自的核心校验规则约束，空字符串可用于清除黑名单。 */
    record UpdateParameterRequestDTO(@NotNull @Size(max = 1024) String value) {}

    /** 参数标识及保存的字符串值。 */
    record ParameterResponseDTO(String key, String value) {}
}
