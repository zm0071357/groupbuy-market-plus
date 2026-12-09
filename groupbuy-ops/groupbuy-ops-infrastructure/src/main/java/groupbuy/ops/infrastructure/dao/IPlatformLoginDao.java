package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.PlatformLoginPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 读写平台登录标识及其唯一约束。 */
@Mapper
public interface IPlatformLoginDao {
    /** 按全局用户名查询登录标识。 */
    PlatformLoginPO findByUsername(@Param("username") String username);

    /** 按已验证邮箱查询登录标识。 */
    PlatformLoginPO findByEmail(@Param("email") String email);

    /** 按账号类型和账号编号查询登录标识。 */
    PlatformLoginPO findByAccount(@Param("type") String type, @Param("id") long id);

    /** 插入账号对应的全局用户名。 */
    int reserveUsername(@Param("type") String type, @Param("id") long id, @Param("username") String username);

    /** 写入商城开发者的已验证邮箱。 */
    int verifyMerchantEmail(@Param("id") long id, @Param("email") String email);

    /** 按会话版本和启用状态确认绑定。 */
    int bindOperatorEmail(@Param("id") long id, @Param("authVersion") long authVersion, @Param("email") String email);
}
