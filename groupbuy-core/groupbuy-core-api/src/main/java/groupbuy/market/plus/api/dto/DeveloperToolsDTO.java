package groupbuy.market.plus.api.dto;

import java.util.List;

/** Core 与 OPS 间受保护的诊断接口。不返回密钥及真实用户资料。 */
public final class DeveloperToolsDTO {
    private DeveloperToolsDTO() {}
    public record TestTarget(String testUrl) {}
    public record Profile(String userId) {
        @Override public String toString() { return "Profile[protected]"; }
    }
    public record ProfileCheck(Integer httpStatus,String code,List<String> fields) {}
    public record Scenario(String scenario) {}
    public record Readiness(boolean signingReady, boolean testConfigured, boolean testApproved, String testUrl) {}
    public record Step(String eventId,String action,List<String> orders,int httpStatus,String code,long elapsedMs) {}
}
