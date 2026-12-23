package groupbuy.ops.api.mall.integration;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import groupbuy.ops.api.response.Response;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.io.IOException;

/** 商城运营工作台的免拼开关和机会获取门槛。 */
@RequestMapping("/workspace/api/v1/mall/skip-group-threshold")
public interface MallSkipGroupThresholdApi {

    /** 查询免拼设置，未保存时返回默认设置。 */
    @GetMapping
    ResponseEntity<Response<ThresholdResponseDTO>> get();

    /** 保存本商城的免拼开关和机会获取门槛。 */
    @PutMapping
    ResponseEntity<Response<ThresholdResponseDTO>> save(@Valid @RequestBody ThresholdRequestDTO request);

    /** 开关及获得一次免拼机会所需的有效订单笔数。 */
    record ThresholdRequestDTO(
            @NotNull @JsonDeserialize(using = EnabledDeserializer.class) Boolean enabled,
            @NotNull @Min(1) @JsonDeserialize(using = RequiredOrdersDeserializer.class) Integer requiredOrders) {
    }

    /** 商城保存的开关和订单笔数门槛。 */
    record ThresholdResponseDTO(boolean enabled, int requiredOrders) {
    }

    /** 只接受 JSON 布尔值，避免隐式开启免拼。 */
    final class EnabledDeserializer extends JsonDeserializer<Boolean> {
        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_TRUE) && !parser.hasToken(JsonToken.VALUE_FALSE)) {
                return context.reportInputMismatch(Boolean.class, "免拼开关必须为布尔值");
            }
            return parser.getBooleanValue();
        }
    }

    /** 只接受 JSON 整数，避免以小数或字符串保存笔数。 */
    final class RequiredOrdersDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "免拼所需订单笔数必须为整数");
            }
            return parser.getIntValue();
        }
    }
}
