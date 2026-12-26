package groupbuy.sdk.server.protocol;

import java.nio.charset.StandardCharsets;
import groupbuy.sdk.protocol.JsonCodec;
import lombok.Getter;

/** 按既有协议输出原始内容，宿主不得再次封装。 */
@Getter
public final class OutboundResponse {
    private final int status;
    private final String contentType;
    private final byte[] body;
    private OutboundResponse(int status, String contentType, byte[] body) {
        this.status = status;
        this.contentType = contentType;
        this.body = body;
    }
    public byte[] getBody() { return body.clone(); }
    public static OutboundResponse text(int status, String result) {
        return new OutboundResponse(status, "text/plain; charset=utf-8", result.getBytes(StandardCharsets.UTF_8));
    }
    public static OutboundResponse json(Object value, int limit) {
        byte[] body = JsonCodec.write(value);
        if (body.length > limit) return text(503, "RESPONSE_TOO_LARGE");
        return new OutboundResponse(200, "application/json; charset=utf-8", body);
    }
}
