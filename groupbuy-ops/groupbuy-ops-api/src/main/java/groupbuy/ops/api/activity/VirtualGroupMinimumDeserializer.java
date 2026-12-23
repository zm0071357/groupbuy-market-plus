package groupbuy.ops.api.activity;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;

/** 虚拟成团的最低真实付款人数只接受 JSON 整数，空值表示关闭。 */
public final class VirtualGroupMinimumDeserializer extends JsonDeserializer<Integer> {
    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return context.reportInputMismatch(Integer.class, "虚拟成团最低真实付款人数必须为整数");
        }
        return parser.getIntValue();
    }
}
