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

/** 从商城运营工作台读取和保存本商城的老带新新客门槛。 */
@RequestMapping("/workspace/api/v1/mall/customer-eligibility-rule")
public interface MallCustomerEligibilityRuleApi {

    /** 读取商城当前配置，未单独保存时返回默认门槛。 */
    @GetMapping
    ResponseEntity<Response<RuleResponseDTO>> get();

    /** 更新两个门槛，供后续新团使用。 */
    @PutMapping
    ResponseEntity<Response<RuleResponseDTO>> save(@Valid @RequestBody RuleRequestDTO request);

    /** 注册时长必须小于指定天数，已完成订单数可等于上限。 */
    record RuleRequestDTO(
            @NotNull @Min(1) @JsonDeserialize(using = ThresholdIntegerDeserializer.class) Integer newCustomerDays,
            @NotNull @Min(0) @JsonDeserialize(using = ThresholdIntegerDeserializer.class) Integer maxCompletedOrders) {
    }

    /** 已生效的新客门槛。 */
    record RuleResponseDTO(int newCustomerDays, int maxCompletedOrders) {
    }

    /** 只接受 JSON 整数字面量，校验局限于本接口的两项门槛。 */
    final class ThresholdIntegerDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "老带新门槛必须为整数");
            }
            return parser.getIntValue();
        }
    }
}
