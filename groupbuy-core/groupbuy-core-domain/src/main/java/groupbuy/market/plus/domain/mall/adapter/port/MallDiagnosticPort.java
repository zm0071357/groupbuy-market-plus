package groupbuy.market.plus.domain.mall.adapter.port;

import java.util.List;

/** 外部商城独立联调目标和签名试投，不接收任意业务报文。 */
public interface MallDiagnosticPort {
    String target(String mallId);
    boolean approved(String mallId, String url);
    boolean saveTarget(String mallId, String url);
    Delivery dispatch(String mallId, String url, TestEvent event);

    record TestEvent(String type, String eventId, String mallId, String scenario, String action, List<String> orders) {}
    record Delivery(int httpStatus, String code) {}
    record Step(TestEvent event, Delivery result, long elapsedMs) {}
    record Readiness(boolean signingReady, boolean testConfigured, boolean testApproved, String testUrl) {}
}
