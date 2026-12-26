package groupbuy.ops.infrastructure.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import groupbuy.ops.domain.mall.integration.adapter.port.DeveloperCorePort;
import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.enums.OpsErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;
import groupbuy.ops.types.exception.OpsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 内网管理调用只发送白名单动作，固定为外部商城，禁止跟随重定向和自动重试。 */
@Component
public class CoreDeveloperToolsGateway implements DeveloperCorePort {
    private final ObjectMapper mapper;
    private final CoreManagementHttpClient client;

    public CoreDeveloperToolsGateway(ObjectMapper mapper,@Value("${groupbuy.ops.core.base-url:}") String base,
            @Value("${groupbuy.ops.core.admin-token:}") String token) {
        this.mapper = mapper;
        client = new CoreManagementHttpClient(CoreManagementHttpClient.configuredUrl(base), token);
    }

    private <T> T execute(String id,String method,String suffix,Object input,Class<T> type) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9_-]{0,31}")) throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER);
        try {
            JsonNode result = client.exchange(mapper,method,"admin/group-buy/malls/"+id+"/diagnostics"+suffix,input,"EXTERNAL");
            if ("0002".equals(result.path("code").asText())) {
                String info = "/target".equals(suffix) ? "请使用平台已批准的专用测试地址。"
                        : "请核对签名密钥、测试地址和输入后重试。";
                throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER,info);
            }
            if ("0004".equals(result.path("code").asText())) throw new MerchantException(MerchantErrorCodeEnum.NOT_FOUND);
            if (!"0000".equals(result.path("code").asText()) || !result.hasNonNull("data")) throw unavailable();
            return mapper.convertValue(result.get("data"),type);
        } catch (OpsException problem) {
            if (problem.getError()==OpsErrorCodeEnum.CORE_WRITE_UNCERTAIN && !"/profile".equals(suffix)) {
                throw new MerchantException(MerchantErrorCodeEnum.OPS_WRITE_UNCERTAIN,"请求结果未确认，请刷新状态或核对测试接收记录后再操作");
            }
            throw unavailable();
        } catch (IllegalArgumentException invalid) { throw unavailable(); }
    }

    @Override public State status(String id) { return execute(id,"GET","",null,State.class); }
    @Override public State configure(String id,String url) { return execute(id,"PUT","/target",Map.of("testUrl",url),State.class); }
    @Override public ProfileCheck profile(String id,String userId) {
        var result = execute(id,"POST","/profile",Map.of("userId",userId),ProfileCheck.class);
        return new ProfileCheck(result.httpStatus(),result.code(),result.fields().stream()
                .filter(Set.of("accountCreatedAt","completedOrderCount","audienceTagIds")::contains).toList());
    }
    @Override public List<Step> simulate(String id,String scenario) {
        return List.of(execute(id,"POST","/simulate",Map.of("scenario",scenario),Step[].class));
    }
    @Override public Snapshot trace(String id,String type,String key) {
        return execute(id,"GET","/trace?type="+URLEncoder.encode(type,StandardCharsets.UTF_8)
                +"&key="+URLEncoder.encode(key,StandardCharsets.UTF_8),null,Snapshot.class);
    }
    private MerchantException unavailable() {
        return new MerchantException(MerchantErrorCodeEnum.OPS_UNAVAILABLE,"暂时无法访问拼团核心诊断服务");
    }
}
