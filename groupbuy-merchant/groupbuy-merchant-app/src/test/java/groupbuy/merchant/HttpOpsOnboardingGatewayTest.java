package groupbuy.merchant;

import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.merchant.infrastructure.gateway.HttpOpsOnboardingGateway;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpOpsOnboardingGatewayTest {

    private static final String APPLICATIONS = "http://ops.example/internal/merchant/v1/onboarding/applications";
    private final HttpOpsOnboardingGateway gateway = new HttpOpsOnboardingGateway();
    private MockRestServiceServer server;

    @BeforeEach
    void configure() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://ops.example");
        server = MockRestServiceServer.bindTo(builder).build();
        ReflectionTestUtils.setField(gateway, "client", builder.build());
        ReflectionTestUtils.setField(gateway, "serviceToken", "test-service-credential");
    }

    @Test
    void usesServiceAuthorizationAndServerIssuedIdempotencyKey() {
        server.expect(requestTo(APPLICATIONS)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-service-credential"))
                .andExpect(header("X-Merchant-Actor-Id", "42"))
                .andExpect(header("Idempotency-Key", "backend-stored-key"))
                .andExpect(jsonPath("$.name").value("测试商城"))
                .andExpect(jsonPath("$.mallId").doesNotExist())
                .andRespond(withSuccess("""
                        {"code":"0000","info":"成功","data":{"id":19,"status":"PENDING_REVIEW","openingPending":false,"version":0}}
                        """, MediaType.APPLICATION_JSON));

        var result = gateway.submit(42L, "backend-stored-key",
                new ApplicationDetailsVO("测试商城", "https://mall.example/callback", "张三", "merchant@example.com"));
        assertEquals(19L, result.id());
        assertEquals("PENDING_REVIEW", result.status());
        server.verify();
    }

    @Test
    void scopesReadAndPreservesApplicantNotFoundSemantics() {
        server.expect(requestTo(APPLICATIONS + "/19")).andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Merchant-Actor-Id", "42"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertEquals(MerchantError.NOT_FOUND, assertThrows(MerchantException.class,
                () -> gateway.detail(42L, 19L)).getError());
        server.verify();
    }

    @Test
    void forwardsTheApplicantsVersionAndPreservesStaleWriteConflict() {
        String callback = "https://mall.example/updated";
        server.expect(requestTo(APPLICATIONS + "/19/callback")).andExpect(method(HttpMethod.PUT))
                .andExpect(header("X-Merchant-Actor-Id", "42"))
                .andExpect(jsonPath("$.callbackUrl").value(callback))
                .andExpect(jsonPath("$.version").value(7))
                .andRespond(withStatus(HttpStatus.CONFLICT));
        assertEquals(MerchantError.CONFLICT, assertThrows(MerchantException.class,
                () -> gateway.updateCallback(42L, 19L, 7L, callback)).getError());
        server.verify();
    }
}
