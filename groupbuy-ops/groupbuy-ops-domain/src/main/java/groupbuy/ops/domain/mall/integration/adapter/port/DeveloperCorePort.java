package groupbuy.ops.domain.mall.integration.adapter.port;

import groupbuy.ops.domain.mall.integration.model.valobj.DeveloperTools.*;
import java.util.List;

/** 使用平台服务身份访问外部商城专用诊断接口。 */
public interface DeveloperCorePort {
    State status(String mallId);
    State configure(String mallId,String testUrl);
    List<String> profile(String mallId,String userId);
    List<Step> simulate(String mallId,String scenario);
    Snapshot trace(String mallId,String type,String key);
}
