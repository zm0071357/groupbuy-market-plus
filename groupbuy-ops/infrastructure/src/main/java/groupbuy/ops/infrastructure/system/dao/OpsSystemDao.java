package groupbuy.ops.infrastructure.system.dao;

import groupbuy.ops.domain.system.AuditEntry;
import groupbuy.ops.domain.system.PermissionGrant;
import groupbuy.ops.domain.system.PermissionKind;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;

/** 运营库的账号、角色、权限和审计映射。 */
@Mapper
public interface OpsSystemDao {

    String USER_COLUMNS = "id, username, display_name, password_hash, enabled, auth_version";

    /** 在运营管理事务中取得跨实例共享的行锁。 */
    @Select("SELECT code FROM ops_role WHERE code = 'SUPER_ADMIN' FOR UPDATE")
    String lockAdministration();

    /** 统计当前启用且已授予超管角色的账号。 */
    @Select("""
            SELECT COUNT(*)
            FROM ops_user_role r
            JOIN ops_user u ON u.id = r.user_id
            WHERE r.role_code = 'SUPER_ADMIN' AND u.enabled = TRUE
            """)
    long countEnabledSuperAdmins();

    /** 按主键查询账号。 */
    @Results(id = "opsUserRow")
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class, id = true),
            @Arg(column = "username", javaType = String.class),
            @Arg(column = "display_name", javaType = String.class),
            @Arg(column = "password_hash", javaType = String.class),
            @Arg(column = "enabled", javaType = boolean.class),
            @Arg(column = "auth_version", javaType = long.class)
    })
    @Select("SELECT " + USER_COLUMNS + " FROM ops_user WHERE id = #{userId}")
    UserRow findUser(@Param("userId") long userId);

    /** 按规范化账号名查询。 */
    @ResultMap("opsUserRow")
    @Select("SELECT " + USER_COLUMNS + " FROM ops_user WHERE username = #{username}")
    UserRow findUserByUsername(@Param("username") String username);

    /** 按用户 ID 游标正序查询账号。 */
    @ResultMap("opsUserRow")
    @Select("SELECT " + USER_COLUMNS + " FROM ops_user WHERE id > #{afterId} ORDER BY id LIMIT #{limit}")
    List<UserRow> listUsers(@Param("afterId") long afterId, @Param("limit") int limit);

    /** 批量查询本页用户的角色关联。 */
    @ConstructorArgs({
            @Arg(column = "user_id", javaType = long.class),
            @Arg(column = "role_code", javaType = String.class)
    })
    @Select("""
            <script>
            SELECT user_id, role_code
            FROM ops_user_role
            WHERE user_id IN
            <foreach collection="userIds" item="id" open="(" separator="," close=")">
                #{id}
            </foreach>
            ORDER BY user_id, role_code
            </script>
            """)
    List<UserRoleRow> findRoles(@Param("userIds") List<Long> userIds);

    /** 新建账号并返回由数据库分配的自增主键。 */
    @Insert("""
            INSERT INTO ops_user (username, display_name, password_hash)
            VALUES (#{username}, #{displayName}, #{passwordHash})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertUser(NewUserRow user);

    /** 修改账号状态并使旧会话版本失效。 */
    @Update("""
            UPDATE ops_user
            SET enabled = #{enabled}, auth_version = auth_version + 1, updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId}
            """)
    int updateEnabled(@Param("userId") long userId, @Param("enabled") boolean enabled);

    /** 修改密码摘要并使旧会话版本失效。 */
    @Update("""
            UPDATE ops_user
            SET password_hash = #{passwordHash}, auth_version = auth_version + 1, updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId}
            """)
    int updatePassword(@Param("userId") long userId, @Param("passwordHash") String passwordHash);

    /** 删除此账号旧角色关系。 */
    @Delete("DELETE FROM ops_user_role WHERE user_id = #{userId}")
    void deleteRoles(@Param("userId") long userId);

    /** 建立新角色关系，由外键校验角色和账号存在。 */
    @Insert("""
            <script>
            INSERT INTO ops_user_role (user_id, role_code) VALUES
            <foreach collection="roleCodes" item="code" separator=",">
                (#{userId}, #{code})
            </foreach>
            </script>
            """)
    int insertRoles(@Param("userId") long userId, @Param("roleCodes") List<String> roleCodes);

    /** 在角色关系更新的同一事务递增授权版本。 */
    @Update("""
            UPDATE ops_user SET auth_version = auth_version + 1, updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{userId}
            """)
    int bumpAuthVersion(@Param("userId") long userId);

    /** 读取全部有效角色的权限并集。超级管理员拥有整个当前权限目录。 */
    @ConstructorArgs({
            @Arg(column = "code", javaType = String.class, id = true),
            @Arg(column = "parent_code", javaType = String.class),
            @Arg(column = "label", javaType = String.class),
            @Arg(column = "permission_kind", javaType = PermissionKind.class),
            @Arg(column = "sort_order", javaType = int.class)
    })
    @Select("""
            SELECT p.code, p.parent_code, p.label, p.permission_kind, p.sort_order
            FROM ops_permission p
            WHERE EXISTS (
                SELECT 1
                FROM ops_user u
                JOIN ops_user_role ur ON ur.user_id = u.id
                LEFT JOIN ops_role_permission rp ON rp.role_code = ur.role_code AND rp.permission_code = p.code
                WHERE u.id = #{userId} AND u.enabled = TRUE
                  AND (ur.role_code = 'SUPER_ADMIN' OR rp.permission_code IS NOT NULL)
            )
            ORDER BY p.sort_order, p.code
            """)
    List<PermissionGrant> permissions(@Param("userId") long userId);

    /** 追加仅含业务标识和结果的审计条目。 */
    @Insert("""
            INSERT INTO ops_audit_log (actor_id, action, target, outcome)
            VALUES (#{actorId}, #{action}, #{target}, #{outcome})
            """)
    int appendAudit(@Param("actorId") long actorId, @Param("action") String action,
                    @Param("target") String target, @Param("outcome") String outcome);

    /** 按审计 ID 游标正序查询。 */
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class, id = true),
            @Arg(column = "actor_id", javaType = long.class),
            @Arg(column = "action", javaType = String.class),
            @Arg(column = "target", javaType = String.class),
            @Arg(column = "outcome", javaType = String.class),
            @Arg(column = "created_at", javaType = Instant.class)
    })
    @Select("""
            SELECT id, actor_id, action, target, outcome, created_at
            FROM ops_audit_log WHERE id > #{afterId} ORDER BY id LIMIT #{limit}
            """)
    List<AuditEntry> listAudits(@Param("afterId") long afterId, @Param("limit") int limit);

    /** 读取账号时使用的数据库行，与角色关联表单独查询。 */
    record UserRow(long id, String username, String displayName, String passwordHash, boolean enabled, long authVersion) {
        @Override
        public String toString() {
            return "UserRow[id=" + id + ", enabled=" + enabled + ", authVersion=" + authVersion + "]";
        }
    }

    /** 用户角色关系的数据库行。 */
    record UserRoleRow(long userId, String roleCode) {
    }

    /** 新增用户时接收生成主键。 */
    final class NewUserRow {
        private Long id;
        private final String username;
        private final String displayName;
        private final String passwordHash;

        public NewUserRow(String username, String displayName, String passwordHash) {
            this.username = username;
            this.displayName = displayName;
            this.passwordHash = passwordHash;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getUsername() {
            return username;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getPasswordHash() {
            return passwordHash;
        }
    }
}
