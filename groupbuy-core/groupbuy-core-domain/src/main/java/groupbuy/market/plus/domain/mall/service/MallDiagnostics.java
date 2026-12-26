package groupbuy.market.plus.domain.mall.service;

import groupbuy.market.plus.domain.mall.adapter.port.MallDiagnosticPort;
import groupbuy.market.plus.domain.mall.adapter.port.MallDiagnosticPort.*;
import groupbuy.market.plus.domain.mall.adapter.repository.WebhookKeyRepository;
import groupbuy.market.plus.domain.trade.adapter.port.CustomerProfilePort;
import groupbuy.market.plus.types.common.WebhookAddress;
import groupbuy.market.plus.types.enums.ResponseCodeEnum;
import groupbuy.market.plus.types.exception.AppException;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** 联调只生成合成负载，不访问商城订单或正式通知任务。 */
@Service
public class MallDiagnostics {
    private final MallDiagnosticPort port;
    private final WebhookKeyRepository keys;
    private final CustomerProfilePort profiles;

    public MallDiagnostics(MallDiagnosticPort port, WebhookKeyRepository keys, CustomerProfilePort profiles) {
        this.port = port;
        this.keys = keys;
        this.profiles = profiles;
    }

    /** 已生成但未启用的密钥不能作为有效签名。 */
    public Readiness status(String mallId) {
        var key = keys.status(mallId);
        String url = port.target(mallId);
        boolean signing = key != null && (key.legacy() || key.activeVersion() != null && key.ready());
        return new Readiness(signing,url != null,url != null && port.approved(mallId,url),url);
    }

    /** 显式提交空串可清除测试地址，其他情况必须逐商城精确批准。 */
    public void configure(String mallId, String url) {
        if (url == null || (!url.isEmpty() && (!WebhookAddress.isValid(url) || url.length() > 1024
                || !URI.create(url).getRawPath().endsWith("/trade/test-notify") || !port.approved(mallId,url)))) {
            throw invalid("仅可登记已批准的专用测试地址");
        }
        if (!port.saveTarget(mallId, url.isEmpty() ? null : url)) throw invalid("未能保存测试地址");
    }

    /** 只返回字段是否可用，绝不返回测试用户的资料和标签值。 */
    public record ProfileCheck(Integer httpStatus,String code,List<String> fields) {}

    public ProfileCheck profile(String mallId, String userId) {
        if (userId == null || userId.isBlank() || userId.length() > 32 || !userId.equals(userId.strip())
                || userId.chars().anyMatch(Character::isISOControl)) throw invalid("测试用户编号无效");
        var query = profiles.inspect(mallId,userId);
        var profile = query.profile();
        if (profile.isEmpty()) return new ProfileCheck(query.httpStatus(),query.code(),List.of());
        List<String> fields = new ArrayList<>();
        if (profile.get().accountCreatedAt() != null) fields.add("accountCreatedAt");
        if (profile.get().completedOrderCount() != null) fields.add("completedOrderCount");
        if (profile.get().audienceTagIds() != null) fields.add("audienceTagIds");
        return new ProfileCheck(query.httpStatus(),query.code(),List.copyOf(fields));
    }

    /** 重复通知重用同一事件和原文。测试不进入正式补偿队列。 */
    public List<Step> simulate(String mallId, String scenario) {
        Readiness state = status(mallId);
        if (!state.signingReady() || !state.testApproved()) throw invalid("请先启用签名密钥并登记测试地址");
        String run = "TEST_" + UUID.randomUUID().toString().replace("-","");
        List<String> actions = switch (scenario == null ? "" : scenario) {
            case "TEAM_SUCCESS", "REPEAT_SUCCESS" -> List.of("TEAM_COMPLETED");
            case "TEAM_TIMEOUT", "REPEAT_TIMEOUT" -> List.of("TEAM_TIMEOUT");
            case "LATE_PAYMENT" -> List.of("ORDER_CLOSE_REQUIRED","LATE_PAYMENT_REFUND");
            case "LEADER_REFUND" -> List.of("LEADER_REFUND","LEADER_TRANSFER");
            case "VIRTUAL" -> List.of("VIRTUAL_COMPLETED","ORDER_CLOSE_REQUIRED");
            case "AFTER_REFUND" -> List.of("TEAM_COMPLETED","ORDER_REFUNDED");
            case "OUT_OF_ORDER" -> List.of("ORDER_REFUNDED","TEAM_COMPLETED");
            default -> throw invalid("不支持的联调场景");
        };
        List<Step> steps = new ArrayList<>();
        for (String action : actions) {
            List<String> orders = switch (action) {
                case "TEAM_COMPLETED", "TEAM_TIMEOUT" -> List.of(run+"_A",run+"_B");
                case "LEADER_TRANSFER" -> List.of(run+"_B");
                case "ORDER_CLOSE_REQUIRED" -> List.of(run + ("VIRTUAL".equals(scenario) ? "_B" : "_A"));
                default -> List.of(run+"_A");
            };
            var event = new TestEvent("TEST_ONLY",run+"_"+steps.size(),mallId,scenario,action,orders);
            steps.add(send(mallId,state.testUrl(),event));
            if (scenario.startsWith("REPEAT_")) steps.add(send(mallId,state.testUrl(),event));
        }
        return List.copyOf(steps);
    }

    private Step send(String mallId, String target, TestEvent event) {
        if (!target.equals(port.target(mallId)) || !port.approved(mallId,target)) throw invalid("测试目标已变更");
        long start = System.nanoTime();
        var result = port.dispatch(mallId,target,event);
        return new Step(event,result,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));
    }
    private AppException invalid(String info) {
        return new AppException(ResponseCodeEnum.ILLEGAL_PARAMETER.getCode(),info);
    }
}
