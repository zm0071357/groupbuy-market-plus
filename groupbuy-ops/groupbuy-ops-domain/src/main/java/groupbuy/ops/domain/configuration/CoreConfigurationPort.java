package groupbuy.ops.domain.configuration;

import java.util.List;

/** 拼团核心服务持有参数的运营入口。 */
public interface CoreConfigurationPort {

    /** 查询商城接入配置，按商城号稳定分页。 */
    List<Mall> listMalls(String afterMallId, int limit);

    /** 登记新商城并取得本次签发的凭证。 */
    Credential registerMall(String mallId, String name, String callbackUrl);

    /** 按入驻申请标识幂等登记，重放时凭证明文为空。 */
    Credential registerMallApplication(String registrationId, String mallId, String name, String callbackUrl);

    /** 单独更新商城资料，保留当前启停状态。 */
    void updateMallProfile(String mallId, String name, String callbackUrl);

    /** 单独设置商城启停状态。 */
    void setMallEnabled(String mallId, boolean enabled);

    /** 轮换接入凭证。 */
    Credential rotateMallCredential(String mallId);

    /** 查阅核心服务已保存的全局参数。 */
    List<Parameter> listParameters();

    /** 保存一项全局参数。 */
    Parameter updateParameter(String key, String value);

    /** 商城接入配置的公开视图。 */
    record Mall(String mallId, String name, boolean enabled, String callbackUrl) {
    }

    /** 仅用于本次凭证签发响应。 */
    record Credential(String mallId, String token) {
        @Override
        public String toString() {
            return "Credential[mallId=" + mallId + "]";
        }
    }

    /** 一个全局参数及其已保存的值。 */
    record Parameter(String key, String value) {
    }
}
