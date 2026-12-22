package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Param;

/** 保存商城老带新用户资格查询服务地址及加密后的调用凭证。 */
public interface MallCustomerProfileConfigurationDao {
    /** 查找本商城可公开展示的地址。 */
    String findUrl(@Param("mallId") String mallId);

    /** 原子更新同商城下的地址和密文。 */
    void save(@Param("mallId") String mallId, @Param("url") String url, @Param("credential") byte[] credential);
}
