package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 商品服务配置及密文的持久化接口。 */
public interface MallSkuConfigurationDao {
    /** 查询开发者可见的商品服务地址。 */
    Addresses findAddresses(@Param("mallId") String mallId);

    /** 查询出站连接所需的地址和密文。 */
    Stored find(@Param("mallId") String mallId);

    /** 按商城写入两个地址及对应的服务凭证密文。 */
    void save(@Param("mallId") String mallId, @Param("searchUrl") String searchUrl,
              @Param("verifyUrl") String verifyUrl, @Param("credential") byte[] credential);

    record Addresses(String searchUrl, String verifyUrl) {}

    record Stored(String searchUrl, String verifyUrl, byte[] credential) {}
}
