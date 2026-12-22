package groupbuy.ops.domain.mall.management.adapter.port;

import java.util.List;

/** 按核心的正式商城资料和接入状态处理运营管理。 */
public interface ICoreMallManagementPort {
    /** 按商城 ID 分页，空游标表示从头开始。 */
    List<MallVO> listMalls(String afterMallId, int limit);

    /** 查询正式商城是否存在，包括已停用的商城。 */
    boolean exists(String mallId);

    /** 直接登记商城并返回首份凭证。 */
    CredentialVO registerMall(String mallId, String name);

    /** 单独修改商城名称。 */
    void renameMall(String mallId, String name);

    /** 单独调整商城启停状态。 */
    void setMallEnabled(String mallId, boolean enabled);

    /** 轮换凭证并返回新凭证。 */
    CredentialVO rotateMallCredential(String mallId);

    /** 运营列表所需的商城资料。 */
    record MallVO(String mallId, String name, boolean enabled) {
    }

    /** 当次签发的商城凭证，禁止写入日志。 */
    record CredentialVO(String mallId, String token) {
        @Override
        public String toString() {
            return "CredentialVO[mallId=" + mallId + "]";
        }
    }
}
