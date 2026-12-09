package groupbuy.merchant.infrastructure.gateway;

import groupbuy.merchant.domain.onboarding.adapter.port.OpsOnboardingPort;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationDetailsVO;
import groupbuy.merchant.domain.onboarding.model.valobj.ApplicationProgressVO;
import groupbuy.merchant.types.MerchantError;
import groupbuy.merchant.types.MerchantException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** 按运营内网协议转发已认证申请人的商城资料及查询。 */
@Component
public class HttpOpsOnboardingGateway implements OpsOnboardingPort {

    private static final String BASE = "/internal/merchant/v1/onboarding/applications";
    private static final ParameterizedTypeReference<Envelope<ApplicationProgressVO>> APPLICATION =
            new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<Envelope<List<ApplicationProgressVO>>> APPLICATIONS =
            new ParameterizedTypeReference<>() {};

    @Value("${groupbuy.merchant.ops.base-url:http://127.0.0.1:8092}")
    private String baseUrl;
    @Value("${groupbuy.merchant.ops.service-token:}")
    private String serviceToken;
    private RestClient client;

    /** 使用固定下游地址和有界连接、读取超时创建客户端。 */
    @PostConstruct
    public void initialize() {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(httpClient);
        requests.setReadTimeout(Duration.ofSeconds(8));
        client = RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
    }

    /** 传递商家后端保存的幂等键及受信申请人 ID。 */
    @Override
    public ApplicationProgressVO submit(long applicantId, String idempotencyKey, ApplicationDetailsVO details) {
        return exchange(request(HttpMethod.POST, BASE, applicantId).header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON).body(details), APPLICATION, true);
    }

    /** 读取按申请编号排序的本人申请。 */
    @Override
    public List<ApplicationProgressVO> list(long applicantId, long afterId, int limit) {
        return exchange(request(HttpMethod.GET, BASE + "?afterId={afterId}&limit={limit}", applicantId, afterId,
                limit), APPLICATIONS, false);
    }

    /** 读取本人申请详情。 */
    @Override
    public ApplicationProgressVO detail(long applicantId, long id) {
        return exchange(request(HttpMethod.GET, BASE + "/{id}", applicantId, id), APPLICATION, false);
    }

    /** 通过运营服务在原申请上补交。 */
    @Override
    public ApplicationProgressVO resubmit(long applicantId, long id, long version, ApplicationDetailsVO details) {
        return exchange(request(HttpMethod.POST, BASE + "/{id}/resubmit", applicantId, id)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("name", details.name(), "callbackUrl",
                        details.callbackUrl(), "contactName", details.contactName(), "contactInfo", details.contactInfo(),
                        "version", version)), APPLICATION, true);
    }

    /** 更新待开通申请的回调地址。 */
    @Override
    public ApplicationProgressVO updateCallback(long applicantId, long id, long version, String callbackUrl) {
        return exchange(request(HttpMethod.PUT, BASE + "/{id}/callback", applicantId, id)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("callbackUrl", callbackUrl, "version", version)),
                APPLICATION, true);
    }

    private RestClient.RequestBodySpec request(HttpMethod method, String path, long applicantId, Object... variables) {
        if (serviceToken.isBlank()) {
            throw new MerchantException(MerchantError.OPS_UNAVAILABLE);
        }
        return client.method(method).uri(path, variables).accept(MediaType.APPLICATION_JSON).headers(headers -> {
            headers.setBearerAuth(serviceToken);
            headers.set("X-Merchant-Actor-Id", Long.toString(applicantId));
        });
    }

    private <T> T exchange(RestClient.RequestHeadersSpec<?> request, ParameterizedTypeReference<Envelope<T>> type,
                           boolean write) {
        try {
            Envelope<T> result = request.retrieve().body(type);
            if (result != null && "0000".equals(result.code()) && result.data() != null) {
                return result.data();
            }
            throw new MerchantException(write ? MerchantError.OPS_WRITE_UNCERTAIN : MerchantError.OPS_UNAVAILABLE);
        } catch (RestClientResponseException failure) {
            throw new MerchantException(switch (failure.getStatusCode().value()) {
                case 400 -> MerchantError.INVALID_PARAMETER;
                case 404 -> MerchantError.NOT_FOUND;
                case 409 -> MerchantError.CONFLICT;
                case 401, 403 -> MerchantError.OPS_UNAVAILABLE;
                default -> write ? MerchantError.OPS_WRITE_UNCERTAIN : MerchantError.OPS_UNAVAILABLE;
            });
        } catch (RestClientException failure) {
            throw new MerchantException(write ? MerchantError.OPS_WRITE_UNCERTAIN : MerchantError.OPS_UNAVAILABLE);
        }
    }

    private record Envelope<T>(String code, String info, T data) {
    }
}
