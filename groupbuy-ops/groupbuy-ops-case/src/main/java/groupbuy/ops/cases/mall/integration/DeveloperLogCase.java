package groupbuy.ops.cases.mall.integration;

import groupbuy.ops.domain.mall.developer.service.DeveloperMallService;
import groupbuy.ops.domain.mall.integration.adapter.port.DeveloperCorePort;
import groupbuy.ops.domain.mall.integration.adapter.repository.DeveloperLogRepository;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static groupbuy.ops.domain.mall.developer.model.valobj.DeveloperMallPermissionEnum.LOGS;

/** 商城开发者只能查看本商城的脱敏调用及权威交易状态，没有重试真实通知的入口。 */
@Service
public class DeveloperLogCase {
    private static final Set<String> KEYS = Set.of("OUT_TRADE_NO","ORDER_ID","TEAM_ID","EVENT_ID");
    private final DeveloperMallService access;
    private final DeveloperCorePort core;
    private final DeveloperLogRepository records;
    private final int retention;

    public DeveloperLogCase(DeveloperMallService access,DeveloperCorePort core,DeveloperLogRepository records,
                            @Value("${GROUPBUY_DEVELOPER_LOG_DAYS:30}") int days) {
        this.access = access;
        this.core = core;
        this.records = records;
        this.retention = days;
    }

    /** kind 必填。其他条件精确匹配，0 天表示按保留窗口查询。 */
    public Page calls(long actor,String id,String kind,String op,Boolean passed,Boolean test,String type,String key,
                      long before,int limit,int days) {
        access.requirePermission(id,actor,LOGS);
        if (kind == null || !Set.of("API","SERVICE","NOTIFY").contains(kind)
                || op != null && !op.matches("[A-Z_]{1,48}")) throw invalid();
        if (key != null || type != null) validateKey(type,key,true);
        Filter q = filter(kind,op,passed,test,type,key,before,limit,days);
        return page(records.list(id,q,null,List.of()),limit);
    }

    /** 历史交易可能没有调用记录，失败的锁单也可能只有日志而没有订单。 */
    public Trace trace(long actor,String id,String type,String key,long before,int limit) {
        access.requirePermission(id,actor,LOGS);
        validateKey(type,key,false);
        var q = filter(null,null,null,null,type,key,before,limit,0);
        Snapshot snapshot = core.trace(id,type,key);
        String team = snapshot.team() == null ? null : snapshot.team().teamId();
        List<String> numbers = snapshot.orders().stream().map(Order::outTradeNo).distinct().limit(100).toList();
        return new Trace(snapshot,page(records.list(id,q,team,numbers),limit));
    }

    private void validateKey(String type,String key,boolean allowRequest) {
        if (type == null || key == null || !key.matches("[A-Za-z0-9][A-Za-z0-9.:_-]{0,127}")
                || !KEYS.contains(type) && !(allowRequest && "REQUEST_ID".equals(type))) throw invalid();
    }

    private Filter filter(String kind,String op,Boolean passed,Boolean test,String type,String key,
                          long before,int limit,int days) {
        if (limit < 1 || limit > 100 || before < 0 || days < 0 || days > 365) throw invalid();
        int window = days == 0 ? retention : Math.min(days,retention);
        return new Filter(kind,op,passed,test,type,key,before,limit+1,Instant.now().minus(window,ChronoUnit.DAYS));
    }

    private Page page(List<Call> list,int limit) {
        return new Page(list.stream().limit(limit).toList(),list.size()>limit ? Long.toString(list.get(limit-1).id()) : null);
    }

    private MerchantException invalid() { return new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER); }
}
