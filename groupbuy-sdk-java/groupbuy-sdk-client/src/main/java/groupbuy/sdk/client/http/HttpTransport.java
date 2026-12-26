package groupbuy.sdk.client.http;

import java.io.IOException;

/** 自定义传输须遵守剩余时间预算、禁止重定向、不得自行重试。 */
@FunctionalInterface
public interface HttpTransport {
    HttpResponse execute(HttpRequest request) throws IOException;
}
