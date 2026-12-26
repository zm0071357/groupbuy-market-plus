package groupbuy.sdk.client.http;

import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.util.Timeout;
import java.io.*;
import java.util.concurrent.*;

/** 每客户端复用连接池，取消计时器覆盖等待连接、发送和读取的总预算。 */
public final class ApacheHttpTransport implements HttpTransport, Closeable {
    private final CloseableHttpClient client = HttpClients.custom().disableAutomaticRetries()
            .disableRedirectHandling().disableCookieManagement().disableAuthCaching().build();
    private final ScheduledThreadPoolExecutor deadlines = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "groupbuy-http-timeout");
        thread.setDaemon(true);
        return thread;
    });

    public ApacheHttpTransport() { deadlines.setRemoveOnCancelPolicy(true); }

    @Override
    public HttpResponse execute(HttpRequest request) throws IOException {
        int left = request.getRemainingMillis();
        HttpUriRequestBase call = new HttpUriRequestBase(request.getMethod(), request.getUri());
        call.setConfig(RequestConfig.custom().setConnectionRequestTimeout(Timeout.ofMilliseconds(Math.min(500, left)))
                .setConnectTimeout(Timeout.ofMilliseconds(Math.min(2000, left)))
                .setResponseTimeout(Timeout.ofMilliseconds(Math.min(5000, left))).build());
        call.setHeader("Authorization", request.getAuthorization());
        call.setHeader("Accept", "application/json");
        byte[] bytes = request.getBody();
        if (bytes != null) call.setEntity(new ByteArrayEntity(bytes, ContentType.APPLICATION_JSON));
        ScheduledFuture<?> timer = deadlines.schedule(() -> { call.cancel(); }, left, TimeUnit.MILLISECONDS);
        try {
            return client.execute(call, response -> {
                if (response.getEntity() == null) return new HttpResponse(response.getCode(), "");
                try (InputStream in = response.getEntity().getContent()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] chunk = new byte[8192];
                    for (int count; (count = in.read(chunk)) != -1;) {
                        if (out.size() + count > 2097152) {
                            call.cancel();
                            throw new IOException("响应体超限");
                        }
                        out.write(chunk, 0, count);
                    }
                    return new HttpResponse(response.getCode(), out.toByteArray());
                }
            });
        } finally {
            timer.cancel(false);
        }
    }

    @Override
    public void close() throws IOException {
        deadlines.shutdownNow();
        client.close();
    }
}
