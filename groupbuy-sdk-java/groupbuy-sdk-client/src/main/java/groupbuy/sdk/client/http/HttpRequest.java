package groupbuy.sdk.client.http;

import lombok.Getter;
import java.net.URI;

/** 单次尝试的不可变快照，禁止记录认证头和 URL。 */
@Getter
public final class HttpRequest {
    private final String method;
    private final URI uri;
    private final String authorization;
    private final byte[] body;
    private final int remainingMillis;
    public HttpRequest(String method, URI uri, String authorization, byte[] body, int remainingMillis) {
        this.method = method;
        this.uri = uri;
        this.authorization = authorization;
        this.body = body == null ? null : body.clone();
        this.remainingMillis = remainingMillis;
    }
    public byte[] getBody() { return body == null ? null : body.clone(); }
}
