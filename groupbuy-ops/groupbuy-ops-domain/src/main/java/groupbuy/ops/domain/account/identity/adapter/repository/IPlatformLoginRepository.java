package groupbuy.ops.domain.account.identity.adapter.repository;

import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO;
import groupbuy.ops.domain.account.identity.model.valobj.PlatformLoginIdentityVO.AccountTypeEnum;

import java.util.Optional;

/** 查询和维护全平台唯一的用户名及已验证邮箱。 */
public interface IPlatformLoginRepository {

    /** 按规范化用户名定位登录账号。 */
    Optional<PlatformLoginIdentityVO> findByUsername(String username);

    /** 按规范化且已验证的邮箱定位登录账号。 */
    Optional<PlatformLoginIdentityVO> findByEmail(String email);

    /** 按规范化邮箱查询已验证或已预留的登录标识。 */
    Optional<PlatformLoginIdentityVO> findByClaimedEmail(String email);

    /** 按业务归属获取当前登录标识。 */
    Optional<PlatformLoginIdentityVO> findByAccount(AccountTypeEnum accountType, long accountId);

    /** 为同事务创建的账号占用用户名，用户名已存在时返回 false。 */
    boolean reserveUsername(AccountTypeEnum accountType, long accountId, String username);

    /** 为新建的商家账号保存已验证邮箱，邮箱已被占用时返回 false。 */
    boolean verifyMerchantEmail(long accountId, String email);

    /** 为有效运营会话首次绑定邮箱，校验失败或已绑定邮箱时返回 false。 */
    boolean bindOperatorEmail(long accountId, long authVersion, String email);
}
