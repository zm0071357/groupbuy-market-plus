package groupbuy.ops.infrastructure.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShopCallbackGatewayServiceTest {

    @Test
    void signatureVerifiesWithThePlatformPublicKey() throws Exception {
        var keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var gateway = new ShopCallbackGatewayService();
        ReflectionTestUtils.setField(gateway, "signingKey", Base64.getEncoder().encodeToString(keys.getPrivate().getEncoded()));

        String timestamp = "1765368000";
        byte[] body = "{\"eventId\":\"event-1\"}".getBytes(StandardCharsets.UTF_8);
        String signed = ReflectionTestUtils.invokeMethod(gateway, "sign", timestamp, body);

        Signature verifier = Signature.getInstance("Ed25519");
        verifier.initVerify(keys.getPublic());
        verifier.update((timestamp + ".").getBytes(StandardCharsets.US_ASCII));
        verifier.update(body);
        assertTrue(verifier.verify(Base64.getDecoder().decode(signed)));
    }

    @Test
    void callbackTargetsMustExactlyMatchAnApprovedHttpsEndpoint() {
        var gateway = new ShopCallbackGatewayService();
        ReflectionTestUtils.setField(gateway, "allowedUrls", "https://mall.example.test/review");
        assertThrows(IllegalStateException.class,
                () -> ReflectionTestUtils.invokeMethod(gateway, "allowedTarget", "https://mall.example.test/other"));
        assertThrows(IllegalStateException.class,
                () -> ReflectionTestUtils.invokeMethod(gateway, "allowedTarget", "http://mall.example.test/review"));
    }
}
