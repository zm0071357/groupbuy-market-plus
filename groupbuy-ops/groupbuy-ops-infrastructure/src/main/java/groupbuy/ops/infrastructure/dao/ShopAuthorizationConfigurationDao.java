package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 保存商城授权核验配置及加密后的服务凭证。 */
public interface ShopAuthorizationConfigurationDao {
    /** 返回首页可展示的核验地址。 */
    String findUrl(@Param("mallId") String mallId);

    /** 返回用于服务端核验的配置。 */
    Stored find(@Param("mallId") String mallId);

    /** 按商城原子更新核验地址和密文。 */
    void save(@Param("mallId") String mallId, @Param("url") String url, @Param("credential") byte[] credential);

    /** 仅供基础设施读取的配置数据。 */
    record Stored(String verificationUrl, byte[] credential) {}
}
