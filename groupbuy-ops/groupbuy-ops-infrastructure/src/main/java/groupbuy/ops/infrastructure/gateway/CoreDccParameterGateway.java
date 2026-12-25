package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.account.ops.configuration.adapter.port.CoreDccParameterPort;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.OpsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** 通过核心管理接口读取和保存全局 DCC 参数。 */
@Component
public class CoreDccParameterGateway implements CoreDccParameterPort {
    private static final String PARAMETERS_PATH = "admin/group-buy/dcc/config";
    private static final Pattern PARAMETER_KEY = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final ObjectMapper mapper;
    private final CoreManagementHttpClient management;

    /** 使用部署配置的地址和管理凭证访问核心服务。 */
    public CoreDccParameterGateway(ObjectMapper mapper,
            @Value("${groupbuy.ops.core.base-url:}") String baseUrl,
            @Value("${groupbuy.ops.core.admin-token:}") String token) {
        this.mapper = mapper;
        this.management = new CoreManagementHttpClient(CoreManagementHttpClient.configuredUrl(baseUrl), token);
    }

    /** 返回核心当前登记的参数和有效值，包含尚未保存的默认值。 */
    @Override
    public List<ParameterVO> listParameters() {
        JsonNode data = data(management.exchange(mapper, "GET", PARAMETERS_PATH, null), OpsErrorCodeEnum.CORE_UNAVAILABLE);
        if (!data.isArray()) {
            throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
        }
        List<ParameterVO> parameters = new ArrayList<>(data.size());
        for (JsonNode parameter : data) {
            parameters.add(parameter(parameter, OpsErrorCodeEnum.CORE_UNAVAILABLE));
        }
        return List.copyOf(parameters);
    }

    /** 提交参数值并返回核心校验归一化后的结果。允许使用空字符串清除黑名单。 */
    @Override
    public ParameterVO updateParameter(String key, String value) {
        if (key == null || !PARAMETER_KEY.matcher(key).matches() || value == null) {
            throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
        }
        JsonNode envelope = management.exchange(mapper, "PUT", PARAMETERS_PATH + "/" + key, Map.of("value", value));
        if ("E0053".equals(envelope.path("code").textValue())) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN, "参数已保存，刷新通知发送失败。可核对当前值后重试同一参数。");
        }
        ParameterVO saved = parameter(data(envelope, OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN),
                OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        if (!key.equals(saved.key())) {
            throw new OpsException(OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN);
        }
        return saved;
    }

    private static JsonNode data(JsonNode envelope, OpsErrorCodeEnum incomplete) {
        return switch (envelope.path("code").textValue()) {
            case "0000" -> envelope.path("data");
            case "0002" -> throw new OpsException(OpsErrorCodeEnum.INVALID_PARAMETER);
            case "E0043" -> throw new OpsException(OpsErrorCodeEnum.CORE_UNAVAILABLE);
            default -> throw new OpsException(incomplete);
        };
    }

    private static ParameterVO parameter(JsonNode data, OpsErrorCodeEnum incomplete) {
        JsonNode key = data.path("key");
        JsonNode value = data.path("value");
        if (!key.isTextual() || !PARAMETER_KEY.matcher(key.textValue()).matches() || !value.isTextual()) {
            throw new OpsException(incomplete);
        }
        return new ParameterVO(key.textValue(), value.textValue());
    }
}
