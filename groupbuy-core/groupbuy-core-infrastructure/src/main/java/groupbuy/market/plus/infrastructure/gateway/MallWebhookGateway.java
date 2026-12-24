package groupbuy.market.plus.infrastructure.gateway;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.TypeReference;
import com.google.common.net.InetAddresses;
import lombok.extern.slf4j.Slf4j;
import okhttp3.ConnectionPool;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.logging.HttpLoggingInterceptor;
import okio.BufferedSink;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** 使用商城各自的密钥向登记地址发送签名通知。 */
@Slf4j
@Component
public class MallWebhookGateway {

    private static final MediaType EVENT_JSON = MediaType.parse("application/json; charset=utf-8");
    private static final String HMAC = "HmacSHA256";
    private static final long MAX_ACK_BYTES = 256;

    private final OkHttpClient client;
    private final Map<String, byte[]> signingKeys;

    public MallWebhookGateway(OkHttpClient baseClient,
                              @Value("${GROUPBUY_MALL_WEBHOOK_SIGNING_KEYS:}") String configuredKeys,
                              @Value("${GROUPBUY_MALL_WEBHOOK_PINNED_IPS:}") String configuredPins) {
        signingKeys = signingKeys(configuredKeys);
        Map<String, InetAddress> pinnedIps = pinnedIps(configuredPins);
        OkHttpClient.Builder builder = baseClient.newBuilder();
        // 商城签名与事件内容不进入通用 HTTP 日志。
        builder.interceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        builder.networkInterceptors().removeIf(HttpLoggingInterceptor.class::isInstance);
        // 公网地址在实际连线解析时校验，内网地址需要在部署侧明确固定，重定向一律交由上游人工处理。
        client = builder.connectionPool(new ConnectionPool()).proxy(Proxy.NO_PROXY)
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .callTimeout(20, TimeUnit.SECONDS)
                .dns(host -> {
                    InetAddress pinned = pinnedIps.get(host);
                    if (pinned != null) {
                        return List.of(pinned);
                    }
                    List<InetAddress> result = baseClient.dns().lookup(host);
                    if (result.isEmpty() || result.stream().anyMatch(address -> !isPublicAddress(address))) {
                        throw new UnknownHostException("商城回调目标需为公网地址或经部署配置固定");
                    }
                    return result;
                })
                .build();
    }

    /** 按任务指定的地址发送，只有 HTTP 2xx 且应答内容为 success 才确认送达。 */
    public boolean send(String mallId, String eventId, String callbackUrl, String payload) {
        byte[] key = signingKeys.get(mallId);
        HttpUrl url = callbackUrl == null ? null : HttpUrl.parse(callbackUrl);
        if (key == null || url == null || !url.isHttps() || !url.username().isEmpty() || !url.password().isEmpty()
                || url.query() != null || url.fragment() != null) {
            log.warn("商城回调配置不可用，商城ID：{}，任务ID：{}", mallId, eventId);
            return false;
        }

        String timestamp = Long.toString(Instant.now().getEpochSecond());
        Request request = new Request.Builder().url(url)
                .header("X-GroupBuy-Event-Id", eventId)
                .header("X-GroupBuy-Timestamp", timestamp)
                .header("X-GroupBuy-Signature", signature(key, timestamp, payload))
                .post(singleAttemptBody(payload))
                .build();
        try (Response response = client.newCall(request).execute()) {
            byte[] ack = response.isSuccessful() ? response.peekBody(MAX_ACK_BYTES).bytes() : null;
            boolean accepted = ack != null && ack.length < MAX_ACK_BYTES
                    && "success".equalsIgnoreCase(new String(ack, StandardCharsets.UTF_8).trim());
            if (!accepted) {
                log.warn("商城回调未被确认，商城ID：{}，任务ID：{}，状态码：{}", mallId, eventId, response.code());
            }
            return accepted;
        } catch (IOException exception) {
            log.warn("商城回调请求失败，商城ID：{}，任务ID：{}，原因：{}", mallId, eventId, exception.getClass().getSimpleName());
            return false;
        }
    }

    private static RequestBody singleAttemptBody(String payload) {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        return new RequestBody() {
            @Override
            public MediaType contentType() {
                return EVENT_JSON;
            }

            @Override
            public long contentLength() {
                return bytes.length;
            }

            @Override
            public void writeTo(BufferedSink sink) throws IOException {
                sink.write(bytes);
            }

            @Override
            public boolean isOneShot() {
                // 让调度统一计算尝试次数，禁止 HTTP 客户端自行重发 503 等响应对应的请求。
                return true;
            }
        };
    }

    private static String signature(byte[] key, String timestamp, String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return HexFormat.of().formatHex(mac.doFinal((timestamp + "\n" + payload).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("商城回调签名初始化失败", exception);
        }
    }

    private static Map<String, byte[]> signingKeys(String json) {
        try {
            Map<String, byte[]> keys = new HashMap<>();
            for (Map.Entry<String, String> entry : configurations(json).entrySet()) {
                byte[] key = Base64.getDecoder().decode(entry.getValue());
                if (key.length < 32) {
                    throw new IllegalArgumentException();
                }
                keys.put(entry.getKey(), key);
            }
            return Map.copyOf(keys);
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("商城回调密钥配置格式无效，需要 Base64 编码的至少 32 字节密钥");
        }
    }

    private static Map<String, InetAddress> pinnedIps(String json) {
        try {
            Map<String, InetAddress> addresses = new HashMap<>();
            for (Map.Entry<String, String> entry : configurations(json).entrySet()) {
                HttpUrl host = HttpUrl.parse("https://" + entry.getKey());
                if (host == null || !host.host().equals(entry.getKey()) || InetAddresses.isInetAddress(host.host())) {
                    throw new IllegalArgumentException();
                }
                addresses.put(host.host(), InetAddresses.forString(entry.getValue()));
            }
            return Map.copyOf(addresses);
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("商城回调固定地址配置格式无效，需要标准 DNS 主机名与 IP 地址");
        }
    }

    private static Map<String, String> configurations(String json) {
        return json.isBlank() ? Map.of() : JSON.parseObject(json, new TypeReference<Map<String, String>>() {});
    }

    private static boolean isPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] raw = address.getAddress();
        int first = Byte.toUnsignedInt(raw[0]);
        int second = Byte.toUnsignedInt(raw[1]);
        if (raw.length == 4) {
            // 排除未指定、共享地址、基准测试和非全局保留地址。
            int third = Byte.toUnsignedInt(raw[2]);
            return first != 0 && first < 224 && !(first == 100 && second >= 64 && second <= 127)
                    && !(first == 198 && (second == 18 || second == 19))
                    && !(first == 192 && second == 0 && third == 0);
        }
        // IPv6 仅接受全球单播，排除可将请求转向内网 IPv4 的转换地址。
        return (first & 0xE0) == 0x20 && !(first == 0x20 && second == 0x02)
                && !(first == 0x20 && second == 0x01 && raw[2] == 0 && raw[3] == 0);
    }
}
