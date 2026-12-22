package groupbuy.ops.trigger.http;

import groupbuy.ops.api.account.ops.configuration.OpsDccParameterApi;
import groupbuy.ops.api.response.Response;
import groupbuy.ops.cases.account.ops.configuration.DccParameterCaseService;
import groupbuy.ops.trigger.http.security.OpsSessionInterceptor;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 将 OPS 会话及参数输入交给 DCC 用例处理。 */
@RestController
public class OpsDccParameterController implements OpsDccParameterApi {
    private final DccParameterCaseService dcc;

    /** 装配全局 DCC 用例。 */
    public OpsDccParameterController(DccParameterCaseService dcc) {
        this.dcc = dcc;
    }

    @Override
    public Response<List<ParameterResponseDTO>> list() {
        return Response.success(dcc.list(OpsSessionInterceptor.requireIdentity()).stream()
                .map(parameter -> new ParameterResponseDTO(parameter.key(), parameter.value())).toList());
    }

    @Override
    public Response<ParameterResponseDTO> update(String key, UpdateParameterRequestDTO request) {
        var parameter = dcc.update(OpsSessionInterceptor.requireIdentity(), key, request.value());
        return Response.success(new ParameterResponseDTO(parameter.key(), parameter.value()));
    }
}
