package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 保存商城店铺资料服务地址及加密后的调用凭证。 */
public interface MallShopDirectoryConfigurationDao {
    /** 查找本商城可公开展示的地址。 */
    String findUrl(@Param("mallId") String mallId);

    /** 查找供服务端调用的地址和密文。 */
    Stored find(@Param("mallId") String mallId);

    /** 原子更新同商城下的地址和密文。 */
    void save(@Param("mallId") String mallId, @Param("url") String url, @Param("credential") byte[] credential);

    /** 仅供服务端调用的数据。 */
    record Stored(String directoryUrl, byte[] credential) {}
}
