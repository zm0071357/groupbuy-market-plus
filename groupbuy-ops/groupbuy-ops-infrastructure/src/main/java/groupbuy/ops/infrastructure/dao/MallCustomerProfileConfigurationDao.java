package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 保存商城用户资格查询地址及加密后的服务凭证。 */
public interface MallCustomerProfileConfigurationDao {
    /** 查询开发者可见的地址及开关和凭证状态。 */
    Settings findSettings(@Param("mallId") String mallId);

    /** 原子更新商城地址、开关和密文，保留旧密文时须沿用原地址。 */
    void save(@Param("mallId") String mallId, @Param("url") String url, @Param("credential") byte[] credential,
              @Param("bearerEnabled") boolean bearerEnabled, @Param("retainCredential") boolean retainCredential);

    record Settings(String profileUrl, boolean credentialConfigured, boolean bearerEnabled) {}
}
