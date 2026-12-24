package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.domain.mall.model.valobj.MallNotificationConfigVO;
import groupbuy.market.plus.infrastructure.dao.po.MallConnection;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 按商城标识写入配置，按凭证摘要读取接入身份。 */
@Mapper
public interface MallAccessDao {

    /** 保存商城配置及凭证摘要。 */
    void register(@Param("mall") MallConnection mall, @Param("credentialHash") String credentialHash);

    /** 保存由指定入驻申请首次登记的商城。 */
    int registerOnboarding(@Param("mall") MallConnection mall, @Param("credentialHash") String credentialHash,
                           @Param("onboardingId") String onboardingId);

    /** 根据申请标识读取已登记商城，包含停用状态。 */
    MallConnection findByOnboardingId(@Param("onboardingId") String onboardingId);

    /** 按商城标识读取当前配置，包含停用状态。 */
    MallConnection findByMallId(@Param("mallId") String mallId);

    /** 按商城主键分页读取配置。 */
    List<MallConnection> list(@Param("scope") String scope, @Param("ownerAccountId") Long ownerAccountId,
                              @Param("afterMallId") String afterMallId, @Param("limit") int limit);

    /** 按商城主键更新配置。 */
    int update(@Param("scope") String scope, @Param("ownerAccountId") Long ownerAccountId,
               @Param("mallId") String mallId, @Param("name") String name, @Param("enabled") boolean enabled);

    /** 按商城归属更新名称和可选的通知配置。 */
    int updateProfile(@Param("scope") String scope, @Param("ownerAccountId") Long ownerAccountId,
                      @Param("mallId") String mallId, @Param("name") String name,
                      @Param("config") MallNotificationConfigVO notificationConfig);

    /** 按商城主键更新接入状态。 */
    int updateEnabled(@Param("scope") String scope, @Param("ownerAccountId") Long ownerAccountId,
                      @Param("mallId") String mallId, @Param("enabled") boolean enabled);

    /** 按商城主键替换凭证摘要。 */
    int rotateCredential(@Param("scope") String scope, @Param("ownerAccountId") Long ownerAccountId,
                         @Param("mallId") String mallId, @Param("credentialHash") String credentialHash);

    /** 查询并共享锁定商城接入状态，持锁至新增锁单事务结束。 */
    Integer lockEnabledMall(@Param("mallId") String mallId);

    /** 验证在途交易凭证，商城暂停时仍可核验其归属。 */
    String findMallIdByCredentialHash(@Param("credentialHash") String credentialHash);

    /** 按凭证摘要查找启用的商城。 */
    String findActiveMallIdByCredentialHash(@Param("credentialHash") String credentialHash);

    /** 读取入驻联调登记的旧地址，供既有通知任务兼容。 */
    String findRegisteredCallbackUrl(@Param("mallId") String mallId);
}
