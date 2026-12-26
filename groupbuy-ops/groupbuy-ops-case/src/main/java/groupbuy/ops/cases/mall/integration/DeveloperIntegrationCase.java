package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.activity.daily.adapter.port.ShopSkuPort;
import groupbuy.ops.domain.mall.developer.adapter.repository.IDeveloperMallRepository;
import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.port.DeveloperCorePort;
import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.CallObservation;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.domain.mall.operations.adapter.port.MallShopDirectoryPort;
import groupbuy.ops.domain.shop.access.adapter.port.ShopAuthorizationPort;
import groupbuy.ops.domain.shop.access.model.valobj.ShopAuthorization;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.*;
import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.*;

/** 单项测试只允许选择受控查询，不能指定任意 URL、请求方法或正文。 */
@Service
@RequiredArgsConstructor
public class DeveloperIntegrationCase {
    private final DeveloperMallService access;
    private final IDeveloperMallRepository malls;
    private final DeveloperCorePort core;
    private final ShopAuthorizationPort auth;
    private final MallShopDirectoryPort shops;
    private final ShopSkuPort sku;
    private final DeveloperLogRepository logs;

    /** 变更服务版本后不能再复用旧版本的联调通过结果。 */
    public Readiness readiness(long actor,String id) {
        access.requirePermission(id,actor,INTEGRATION);
        var status = core.status(id);
        return new Readiness(status.signingReady(),status.testConfigured(),status.testApproved(),logs.lastAuthenticatedCall(id),
                logs.checks(id,malls.serviceConfigRevision(id)));
    }

    /** 只有接入配置权限能查看和登记测试地址。 */
    public State target(long actor,String id) {
        access.requirePermission(id,actor,CONFIGURATION);
        return core.status(id);
    }

    public State configure(long actor,String id,String url) {
        access.requirePermission(id,actor,CONFIGURATION);
        if (url == null || url.length() > 1024 || (!url.isEmpty() && (!url.startsWith("https://")
                || !url.endsWith("/trade/test-notify")))) throw invalid();
        return core.configure(id,url);
    }

    /** 仅手动试投合成消息，拒绝任何不在清单中的场景。 */
    public List<Step> simulate(long actor,String id,String scenario) {
        access.requirePermission(id,actor,INTEGRATION);
        if (scenario == null || !Set.of("TEAM_SUCCESS","TEAM_TIMEOUT","REPEAT_SUCCESS","REPEAT_TIMEOUT",
                "LATE_PAYMENT","LEADER_REFUND","VIRTUAL","AFTER_REFUND","OUT_OF_ORDER").contains(scenario)) throw invalid();
        return core.simulate(id,scenario);
    }

    /** 在本次请求独立的观察范围内执行，不保存输入值。 */
    public Result probe(long actor,String id,Probe q) {
        access.requirePermission(id,actor,INTEGRATION);
        validate(q);
        long revision = malls.serviceConfigRevision(id);
        long start = System.nanoTime();
        Result result;
        try (var observation = new CallObservation()) {
            String code = "OK";
            String summary;
            try {
                summary = call(id,q);
            } catch (RuntimeException failure) {
                code = observation.reason();
                summary = "未获取有效响应，请检查服务地址、认证、网络和返回字段。";
            }
            result = new Result(UUID.randomUUID().toString(),q.operation(),"OK".equals(code),code,
                    observation.status(),(System.nanoTime()-start)/1_000_000,summary);
        }
        logs.record(id,result,revision);
        return result;
    }

    private String call(String id,Probe q) {
        return switch (q.operation()) {
            case "SHOP_AUTH" -> {
                var result = auth.verify(id,q.operatorId(),q.sessionId(),q.shopId());
                if ("ALLOWED".equals(result.decision())) result.requireAllowed();
                yield "授权结果 " + result.decision() + ("ALLOWED".equals(result.decision()) ? " · " + result.permission() : "");
            }
            case "SHOP_PROFILE" -> {
                var data = shops.lookup(id,List.of(q.shopId()));
                yield data.containsKey(q.shopId()) ? "店铺资料已返回，资格 " + data.get(q.shopId()).shopEligibility()
                        : "返回空列表，请核对测试店铺是否存在。";
            }
            case "SKU_SEARCH" -> "本页返回 " + sku.search(id,q.shopId(),q.keyword(),null,10).items().size() + " 个可售 SKU";
            case "SKU_VERIFY" -> {
                var result = sku.verify(id,q.shopId(),List.of(q.skuId()));
                yield "店铺资格 " + result.shopEligibility() + " · 商品状态 " + result.items().get(0).status();
            }
            case "CUSTOMER" -> {
                var profile = core.profile(id,q.userId());
                if (profile.httpStatus()!=null) CallObservation.http(profile.httpStatus());
                if (profile.fields().isEmpty()) {
                    if ("TIMEOUT".equals(profile.code()) || "NETWORK_ERROR".equals(profile.code()))
                        CallObservation.networkError("TIMEOUT".equals(profile.code()));
                    throw invalid();
                }
                yield "已返回字段 " + String.join("、",profile.fields());
            }
            default -> throw invalid();
        };
    }

    private void validate(Probe q) {
        if (q == null || q.operation() == null) throw invalid();
        if (!"CUSTOMER".equals(q.operation()) && !ShopAuthorization.validValue(q.shopId())) throw invalid();
        boolean valid = switch (q.operation()) {
            case "SHOP_AUTH" -> ShopAuthorization.validValue(q.operatorId()) && ShopAuthorization.validValue(q.sessionId());
            case "SHOP_PROFILE" -> true;
            case "SKU_SEARCH" -> q.keyword() == null || q.keyword().length() <= 64 && q.keyword().chars().noneMatch(Character::isISOControl);
            case "SKU_VERIFY" -> q.skuId()!=null && q.skuId().matches("[A-Za-z0-9][A-Za-z0-9._-]{0,31}");
            case "CUSTOMER" -> ShopAuthorization.validValue(q.userId()) && q.userId().length() <= 32;
            default -> false;
        };
        if (!valid) throw invalid();
    }
    private MerchantException invalid() { return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER); }
}
