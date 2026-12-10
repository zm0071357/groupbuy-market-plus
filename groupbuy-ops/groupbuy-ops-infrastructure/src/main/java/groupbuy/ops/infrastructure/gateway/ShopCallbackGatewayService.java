package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.infrastructure.gateway.dto.CoreMallProfileResponseDTO;
import groupbuy.ops.infrastructure.gateway.dto.ShopReviewCallbackDTO;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** 只投递商城已登记且部署侧明确许可的 HTTPS 地址。 */
@Component
public class ShopCallbackGatewayService {

    private final HttpClient client = HttpClient.newBuilder()
            .proxy(HttpClient.Builder.NO_PROXY)
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    @Resource
    private CoreMallRegistrationGatewayService core;
    @Resource
    private ObjectMapper mapper;

    @Value("${GROUPBUY_SHOP_CALLBACK_ALLOWED_URLS:}")
    private String allowedUrls;
    @Value("${GROUPBUY_SHOP_CALLBACK_SIGNING_KEY:}")
    private String signingKey;
    @Value("${GROUPBUY_SHOP_CALLBACK_KEY_ID:shop-v1}")
    private String keyId;

    /** 使用平台私钥签名并等待商城明确确认。 */
    public void send(ShopReviewCallbackDTO event) {
        String configured = core.findProfile(event.mallId()).map(CoreMallProfileResponseDTO::callbackUrl)
                .orElseThrow(() -> new IllegalStateException("商城当前没有回调配置"));
        URI target = allowedTarget(configured);
        CompletableFuture<HttpResponse<byte[]>> request = null;
        try {
            byte[] payload = mapper.writeValueAsBytes(event);
            String timestamp = Long.toString(Instant.now().getEpochSecond());
            HttpRequest outbound = HttpRequest.newBuilder(target)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("X-Tuan-Event-Id", event.eventId())
                    .header("X-Tuan-Timestamp", timestamp)
                    .header("X-Tuan-Key-Id", keyId)
                    .header("X-Tuan-Signature", sign(timestamp, payload))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
                    .build();
            request = client.sendAsync(outbound, ignored -> new Acknowledgement());
            // 给完整 HTTP 请求设置期限，慢速回包也会释放本轮调度。
            var response = request.get(8, TimeUnit.SECONDS);
            if (response.statusCode() < 200 || response.statusCode() >= 300
                    || !"success".equalsIgnoreCase(new String(response.body(), StandardCharsets.UTF_8).strip())) {
                throw new IllegalStateException("商城尚未确认接收审核结果");
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("商铺开通回调被中断");
        } catch (IOException | GeneralSecurityException | IllegalArgumentException | ExecutionException
                 | TimeoutException failure) {
            throw new IllegalStateException("商铺开通回调未确认");
        } finally {
            if (request != null && !request.isDone()) request.cancel(true);
        }
    }

    private static class Acknowledgement implements HttpResponse.BodySubscriber<byte[]> {

        private final byte[] buffer = new byte[128];
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private int size;
        private Flow.Subscription subscription;

        @Override
        public CompletionStage<byte[]> getBody() {
            return body;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }

        @Override
        public void onNext(List<ByteBuffer> items) {
            for (ByteBuffer item : items) {
                int count = item.remaining();
                if (count > buffer.length - size) {
                    subscription.cancel();
                    body.completeExceptionally(new IllegalStateException("商城回调响应超过允许长度"));
                    return;
                }
                item.get(buffer, size, count);
                size += count;
            }
            subscription.request(1);
        }

        @Override
        public void onError(Throwable failure) {
            body.completeExceptionally(failure);
        }

        @Override
        public void onComplete() {
            body.complete(Arrays.copyOf(buffer, size));
        }
    }

    private URI allowedTarget(String configured) {
        URI target = URI.create(configured);
        if (!"https".equalsIgnoreCase(target.getScheme()) || target.getHost() == null
                || target.getRawUserInfo() != null || target.getRawQuery() != null || target.getRawFragment() != null
                || Arrays.stream(allowedUrls.split(",")).map(String::strip).noneMatch(configured::equals)) {
            throw new IllegalStateException("商城回调地址未获部署许可");
        }
        return target;
    }

    private String sign(String timestamp, byte[] payload) throws GeneralSecurityException {
        byte[] encoded = Base64.getDecoder().decode(signingKey.strip());
        try {
            var privateKey = KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(encoded));
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(privateKey);
            signer.update((timestamp + ".").getBytes(StandardCharsets.US_ASCII));
            signer.update(payload);
            return Base64.getEncoder().encodeToString(signer.sign());
        } finally {
            Arrays.fill(encoded, (byte) 0);
        }
    }
}
