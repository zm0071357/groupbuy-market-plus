package groupbuy.sdk.client.http;

import java.nio.charset.StandardCharsets;

/** HTTP 状态与原始响应，禁止将响应正文放进异常。 */
public final class HttpResponse {
    private final int status;
    private final byte[] body;
    public HttpResponse(int status, byte[] body) { this.status = status; this.body = body.clone(); }
    public HttpResponse(int status, String body) { this(status, body.getBytes(StandardCharsets.UTF_8)); }
    public int getStatus() { return status; }
    public byte[] getBody() { return body.clone(); }
}
