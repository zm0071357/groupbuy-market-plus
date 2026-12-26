package groupbuy.sdk.protocol;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;

/** 私有映射器，毫秒时间戳、带偏移的 ISO 时间均可读取，不修改宿主配置。 */
public final class JsonCodec {
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
            .setSerializationInclusion(JsonInclude.Include.NON_NULL)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.READ_DATE_TIMESTAMPS_AS_NANOSECONDS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private JsonCodec() {}

    /** 只接受完整 JSON 对象。 */
    public static ObjectNode read(byte[] raw) throws IOException {
        JsonNode node = MAPPER.readTree(raw);
        if (node == null || !node.isObject()) throw new IOException("响应必须为 JSON 对象");
        return (ObjectNode) node;
    }

    /** 直接写业务对象，避免用无类型树中转金额。 */
    public static byte[] write(Object value) {
        try { return MAPPER.writeValueAsBytes(value); }
        catch (IOException e) { throw new IllegalArgumentException("请求无法编码"); }
    }

    /** 按声明类型读取，保留十进制字段精度。 */
    public static <T> T decode(byte[] raw, Class<T> type) throws IOException {
        return MAPPER.readValue(raw, type);
    }

    /** 读取业务信封中的数据。 */
    public static <T> T data(byte[] raw, Class<T> type) throws IOException {
        JavaType envelope = MAPPER.getTypeFactory().constructParametricType(Envelope.class, type);
        Envelope<T> decoded = MAPPER.readValue(raw, envelope);
        return decoded.data;
    }

    private static final class Envelope<T> { public T data; }
}
