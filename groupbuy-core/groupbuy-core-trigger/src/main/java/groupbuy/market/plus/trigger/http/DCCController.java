package groupbuy.market.plus.trigger.http;

import groupbuy.market.plus.api.DCCService;
import groupbuy.market.plus.api.dto.DccParameterDTO;
import groupbuy.market.plus.api.dto.UpdateConfigDTO;
import groupbuy.market.plus.api.response.Response;
import groupbuy.market.plus.domain.configuration.model.valobj.DccParameterVO;
import groupbuy.market.plus.domain.configuration.service.DccParameterManagementService;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

/** 核心服务的动态参数管理接口，管理凭证由入口拦截器统一校验。 */
@Slf4j
@RestController
public class DCCController implements DCCService {

    @Resource
    private DccParameterManagementService service;

    /** 查询当前已保存的参数。 */
    @GetMapping("/admin/group-buy/dcc/config")
    public Response<List<DccParameterDTO.ParameterResponseDTO>> list() {
        return success(service.list().stream().map(this::parameterResponse).toList());
    }

    /** 写入指定参数并发布刷新通知。 */
    @PutMapping("/admin/group-buy/dcc/config/{key}")
    public Response<DccParameterDTO.ParameterResponseDTO> update(
            @PathVariable("key") String key, @RequestBody DccParameterDTO.UpdateRequestDTO request) {
        return success(parameterResponse(service.update(key, request.value())));
    }

    /** 保留既有运维接口和响应格式。 */
    @PostMapping("/dcc/config/update")
    @Override
    public Response<UpdateConfigDTO> updateConfig(@RequestParam("key") String key,
                                                  @RequestParam("value") String value) {
        DccParameterVO result = service.update(key, value);
        return success(UpdateConfigDTO.builder().key(result.key()).value(result.value()).build());
    }

    /** 按统一响应结构返回参数及持久化异常。 */
    @ExceptionHandler(AppException.class)
    public Response<Void> businessError(AppException exception) {
        return Response.<Void>builder().code(exception.getCode()).info(exception.getInfo()).build();
    }

    /** 请求体格式错误时返回参数错误。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Response<Void> unreadableRequest() {
        return failure(ResponseCodeEnum.ILLEGAL_PARAMETER);
    }

    /** 动态参数端口失败时返回通用错误。 */
    @ExceptionHandler(RuntimeException.class)
    public Response<Void> unexpectedError(RuntimeException exception) {
        log.error("动态参数操作失败，异常类型：{}", exception.getClass().getSimpleName());
        return failure(ResponseCodeEnum.UN_ERROR);
    }

    private Response<Void> failure(ResponseCodeEnum code) {
        return Response.<Void>builder().code(code.getCode()).info(code.getInfo()).build();
    }

    private DccParameterDTO.ParameterResponseDTO parameterResponse(DccParameterVO parameter) {
        return new DccParameterDTO.ParameterResponseDTO(parameter.key(), parameter.value());
    }

    private <T> Response<T> success(T data) {
        ResponseCodeEnum code = ResponseCodeEnum.SUCCESS;
        return Response.<T>builder().code(code.getCode()).info(code.getInfo()).data(data).build();
    }
}
