package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.account.ops.model.valobj.InternalDeveloperVO;
import groupbuy.ops.infrastructure.dao.po.OpsAuditPO;
import groupbuy.ops.infrastructure.dao.po.OpsNewUserPO;
import groupbuy.ops.infrastructure.dao.po.OpsPermissionPO;
import groupbuy.ops.infrastructure.dao.po.OpsUserPO;
import groupbuy.ops.infrastructure.dao.po.OpsUserRolePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 运营库账号、角色绑定、权限目录及审计的 MyBatis 接口。 */
@Mapper
public interface IOpsSystemDao {

    /** 获取指定管理角色的共享行锁。 */
    String lockAdministration(@Param("roleCode") String roleCode);

    /** 统计持有指定角色且仍启用的账号。 */
    long countEnabledUsersByRole(@Param("roleCode") String roleCode);

    /** 按 ID 查询账号。 */
    OpsUserPO findUser(@Param("userId") long userId);

    /** 按规范化登录名查询账号。 */
    OpsUserPO findUserByUsername(@Param("username") String username);

    /** 按账号 ID 游标升序查询。 */
    List<OpsUserPO> listUsers(@Param("afterId") long afterId, @Param("limit") int limit,
                             @Param("includeInternalDevelopers") boolean includeInternalDevelopers);

    /** 按用户名和显示名称搜索可担任商城负责人的内部开发者。 */
    List<InternalDeveloperVO> findInternalDevelopers(@Param("query") String query, @Param("limit") int limit);

    /** 批量查询账号的角色绑定。 */
    List<OpsUserRolePO> findRoles(@Param("userIds") List<Long> userIds);

    /** 插入账号并回填数据库分配的主键。 */
    int insertUser(OpsNewUserPO user);

    /** 原子更新账号状态和会话版本。 */
    int updateEnabled(@Param("userId") long userId, @Param("enabled") boolean enabled,
                      @Param("authVersion") long authVersion, @Param("expectedAuthVersion") long expectedAuthVersion);

    /** 原子更新密码摘要和会话版本。 */
    int updatePassword(@Param("userId") long userId, @Param("passwordHash") String passwordHash,
                       @Param("authVersion") long authVersion, @Param("expectedAuthVersion") long expectedAuthVersion);

    /** 删除账号的角色绑定。 */
    void deleteRoles(@Param("userId") long userId);

    /** 批量插入已由仓储确认非空的角色编码。 */
    int insertRoles(@Param("userId") long userId, @Param("roleCodes") List<String> roleCodes);

    /** 写入角色变更时间，保留会话版本。 */
    int touchRoleChange(@Param("userId") long userId);

    /** 按目录序号和权限码查询所有权限。 */
    List<OpsPermissionPO> permissionCatalog();

    /** 按给定角色查询数据库已登记的权限绑定，去重后稳定排序。 */
    List<OpsPermissionPO> permissionsForRoles(@Param("roleCodes") List<String> roleCodes);

    /** 追加仅含业务标识和结果的审计记录。 */
    int appendAudit(@Param("actorId") long actorId, @Param("action") String action,
                    @Param("target") String target, @Param("outcome") String outcome);

    /** 按审计 ID 游标升序查询。 */
    List<OpsAuditPO> listAudits(@Param("afterId") long afterId, @Param("limit") int limit);
}
