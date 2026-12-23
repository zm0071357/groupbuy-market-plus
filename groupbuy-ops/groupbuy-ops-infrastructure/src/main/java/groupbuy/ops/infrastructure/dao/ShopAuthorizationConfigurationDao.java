package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 保存商城店铺授权核验地址及加密后的服务凭证。 */
public interface ShopAuthorizationConfigurationDao {
    /** 查询开发者可见的地址及开关和凭证状态。 */
    Settings findSettings(@Param("mallId") String mallId);

    /** 查询出站请求所需的地址、有效开关及凭证密文。 */
    Stored find(@Param("mallId") String mallId);

    /** 原子更新商城地址、开关和密文，保留旧密文时须沿用原地址。 */
    void save(@Param("mallId") String mallId, @Param("url") String url, @Param("credential") byte[] credential,
              @Param("bearerEnabled") boolean bearerEnabled, @Param("retainCredential") boolean retainCredential);

    record Settings(String verificationUrl, boolean credentialConfigured, boolean bearerEnabled) {}

    record Stored(String verificationUrl, byte[] credential, boolean effectiveBearerEnabled) {}
}
