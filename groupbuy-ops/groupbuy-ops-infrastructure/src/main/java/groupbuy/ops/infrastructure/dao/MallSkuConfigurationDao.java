package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 商品服务地址、独立开关及密文的持久化接口。 */
public interface MallSkuConfigurationDao {
    /** 查询开发者可见的商品服务配置。 */
    Settings findSettings(@Param("mallId") String mallId);

    /** 查询出站连接所需的地址、有效开关、密文及其迁移信息。 */
    Stored find(@Param("mallId") String mallId);

    /** 按商城原子更新两项服务配置。 */
    void save(@Param("mallId") String mallId, @Param("search") EndpointWrite search,
              @Param("verify") EndpointWrite verify, @Param("legacySharedMode") boolean legacySharedMode);

    record Settings(String searchUrl, String verifyUrl, boolean searchCredentialConfigured, boolean verifyCredentialConfigured,
                    boolean searchBearerEnabled, boolean verifyBearerEnabled, boolean legacySharedCredential) {}

    record Stored(String searchUrl, String verifyUrl, byte[] searchCredential, byte[] verifyCredential,
                  boolean searchBearerEnabled, boolean verifyBearerEnabled, boolean searchCredentialLegacy,
                  boolean verifyCredentialLegacy, String legacySearchUrl, String legacyVerifyUrl) {}

    record EndpointWrite(String url, byte[] credential, boolean bearerEnabled, boolean retainCredential, boolean submitted) {}
}
