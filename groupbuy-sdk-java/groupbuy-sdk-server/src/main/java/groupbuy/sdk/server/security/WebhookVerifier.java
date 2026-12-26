package groupbuy.sdk.server.security;

import groupbuy.sdk.server.protocol.InboundRequest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.*;
import static groupbuy.sdk.protocol.Checks.require;

/** 对平台投递的原始字节验签。首发和重试分别校验时间，业务防重交给商城。 */
public final class WebhookVerifier {
    private final WebhookKeyProvider keys;
    private final Clock clock;
    private final int window;

    public WebhookVerifier(WebhookKeyProvider keys, Clock clock, int window) {
        require(window > 0 && keys != null && clock != null, "回调时间窗口和密钥源");
        this.keys = keys;
        this.clock = clock;
        this.window = window;
        snapshot();
    }

    private List<byte[]> snapshot() {
        List<String> current = keys.verificationKeys();
        require(current != null && !current.isEmpty() && current.size() <= 2, "回调密钥数量");
        List<byte[]> result = new ArrayList<>();
        for (String value : new ArrayList<>(current)) {
            byte[] key;
            try { key = Base64.getDecoder().decode(value); }
            catch (RuntimeException invalid) { throw new IllegalArgumentException("回调密钥应为 Base64"); }
            require(key.length >= 32, "回调密钥长度");
            result.add(key);
        }
        return result;
    }

    /** 时间戳文本、单个换行、原始正文，不做 JSON 重新序列化。 */
    public boolean verify(InboundRequest request) {
        return !request.getHeaders().containsKey("X-GroupBuy-Test") && verify(request, false);
    }

    /** 测试回调使用独立的带前缀签名，不能作为正式通知重放。 */
    public boolean verifySimulation(InboundRequest request) {
        return "v1".equals(request.single("X-GroupBuy-Test")) && verify(request, true);
    }

    private boolean verify(InboundRequest request, boolean test) {
        String time = request.single("X-GroupBuy-Timestamp");
        String hex = request.single("X-GroupBuy-Signature");
        String event = request.single("X-GroupBuy-Event-Id");
        if (event == null || event.isEmpty() || hex == null || !hex.matches("[0-9a-f]{64}")
                || time == null || !time.matches("[0-9]{1,12}")
                || Math.abs(clock.instant().getEpochSecond() - Long.parseLong(time)) > window) return false;
        byte[] signature = new byte[32];
        for (int i = 0; i < 32; i++) signature[i] = (byte)Integer.parseInt(hex.substring(i*2, i*2+2),16);
        try {
            boolean valid = false;
            byte[] body = request.getBody();
            for (byte[] key : snapshot()) {
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(key, "HmacSHA256"));
                if (test) mac.update("GROUPBUY_TEST_V1\n".getBytes(StandardCharsets.UTF_8));
                mac.update(time.getBytes(StandardCharsets.UTF_8));
                mac.update((byte)10);
                valid |= MessageDigest.isEqual(signature, mac.doFinal(body));
            }
            return valid;
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("回调验签服务不可用");
        }
    }
}
