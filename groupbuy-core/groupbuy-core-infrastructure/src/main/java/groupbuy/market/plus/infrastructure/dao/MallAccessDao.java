package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.infrastructure.dao.po.MallConnection;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 按商城标识写入配置，按凭证摘要读取接入身份。 */
@Mapper
public interface MallAccessDao {

    /** 保存商城配置及凭证摘要。 */
    void register(@Param("mall") MallConnection mall, @Param("credentialHash") String credentialHash);

    /** 按商城主键分页读取配置。 */
    List<MallConnection> list(@Param("afterMallId") String afterMallId, @Param("limit") int limit);

    /** 按商城主键更新配置。 */
    int update(MallConnection mall);

    /** 按商城主键更新名称和回调地址。 */
    int updateProfile(@Param("mallId") String mallId, @Param("name") String name, @Param("callbackUrl") String callbackUrl);

    /** 按商城主键更新接入状态。 */
    int updateEnabled(@Param("mallId") String mallId, @Param("enabled") boolean enabled);

    /** 按商城主键替换凭证摘要。 */
    int rotateCredential(@Param("mallId") String mallId, @Param("credentialHash") String credentialHash);

    /** 按凭证摘要查找启用的商城。 */
    String findActiveMallIdByCredentialHash(@Param("credentialHash") String credentialHash);

    /** 获取商城登记的回调地址，在途任务的投递与接入启停分开。 */
    String findRegisteredCallbackUrl(@Param("mallId") String mallId);
}
