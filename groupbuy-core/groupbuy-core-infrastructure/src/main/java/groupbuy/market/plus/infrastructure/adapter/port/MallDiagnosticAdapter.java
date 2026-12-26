package groupbuy.market.plus.infrastructure.adapter.port;

import com.alibaba.fastjson2.JSON;
import groupbuy.market.plus.domain.mall.adapter.port.MallDiagnosticPort;
import groupbuy.market.plus.infrastructure.dao.MallDiagnosticDao;
import groupbuy.market.plus.infrastructure.gateway.MallWebhookGateway;
import groupbuy.market.plus.types.common.WebhookAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.util.*;
import java.util.stream.Collectors;

/** 只接受部署侧按商城登记的完整地址，禁止运行时覆盖目标。 */
@Component
public class MallDiagnosticAdapter implements MallDiagnosticPort {
    private final MallDiagnosticDao dao;
    private final MallWebhookGateway gateway;
    private final Set<String> entries;
    public MallDiagnosticAdapter(MallDiagnosticDao dao, MallWebhookGateway gateway,
            @Value("${GROUPBUY_MALL_TEST_WEBHOOK_ALLOWED_URLS:}") String approved) {
        this.dao = dao;
        this.gateway = gateway;
        this.entries = Arrays.stream(approved.split(",")).map(String::strip).filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }
    @Override public String target(String mallId) { return dao.target(mallId); }
    @Override public boolean approved(String mallId, String url) {
        if (url == null || !entries.contains(mallId + "=" + url) || !WebhookAddress.isValid(url)) return false;
        URI parsed = URI.create(url);
        return url.length() <= 1024 && parsed.normalize().equals(parsed)
                && parsed.getRawPath().matches("(?:/[a-zA-Z0-9._-]+)*/trade/test-notify");
    }
    @Override public boolean saveTarget(String mallId, String url) {
        return dao.configure(mallId,url) == 1 || Objects.equals(target(mallId),url);
    }
    @Override public Delivery dispatch(String mallId, String url, TestEvent event) {
        if (!approved(mallId,url) || !mallId.equals(event.mallId())) return new Delivery(0,"NOT_ALLOWED");
        return gateway.sendTest(mallId,event.eventId(),url,JSON.toJSONString(event));
    }
}
