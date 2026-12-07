package groupbuy.ops.infrastructure.onboarding;

import groupbuy.ops.domain.onboarding.MallApplication;
import groupbuy.ops.domain.onboarding.MallApplication.Status;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;

/** 运营商城入驻申请的持久化映射。 */
@Mapper
public interface MallApplicationDao {

    String COLUMNS = "id, registration_id, applicant_id, mall_id, name, callback_url, contact_name, contact_info, "
            + "status, rejection_reason, commission_passed, commission_note, created_at, updated_at";

    /** 查询申请，写入时持有同一行的数据库锁。 */
    @Results(id = "mallApplication")
    @ConstructorArgs({
            @Arg(column = "id", javaType = long.class, id = true),
            @Arg(column = "registration_id", javaType = String.class),
            @Arg(column = "applicant_id", javaType = String.class),
            @Arg(column = "mall_id", javaType = String.class),
            @Arg(column = "name", javaType = String.class),
            @Arg(column = "callback_url", javaType = String.class),
            @Arg(column = "contact_name", javaType = String.class),
            @Arg(column = "contact_info", javaType = String.class),
            @Arg(column = "status", javaType = Status.class),
            @Arg(column = "rejection_reason", javaType = String.class),
            @Arg(column = "commission_passed", javaType = boolean.class),
            @Arg(column = "commission_note", javaType = String.class),
            @Arg(column = "created_at", javaType = Instant.class),
            @Arg(column = "updated_at", javaType = Instant.class)
    })
    @Select("<script>SELECT " + COLUMNS + " FROM ops_mall_application WHERE id = #{id}"
            + " <if test='lock'>FOR UPDATE</if></script>")
    MallApplication findById(@Param("id") long id, @Param("lock") boolean lock);

    /** 以申请人和商城标识查找同一申请。 */
    @ResultMap("mallApplication")
    @Select("SELECT " + COLUMNS + " FROM ops_mall_application "
            + "WHERE mall_id = #{mallId} AND applicant_id = #{applicantId}")
    MallApplication findByApplicant(@Param("mallId") String mallId, @Param("applicantId") String applicantId);

    /** 按状态和主键分页读取。 */
    @ResultMap("mallApplication")
    @Select("<script>SELECT " + COLUMNS + " FROM ops_mall_application WHERE id &gt; #{afterId}"
            + " <if test='status != null'>AND status = #{status}</if> ORDER BY id LIMIT #{limit}</script>")
    List<MallApplication> list(@Param("status") Status status, @Param("afterId") long afterId,
                               @Param("limit") int limit);

    /** 按状态统计申请。 */
    @Select("SELECT COUNT(*) FROM ops_mall_application WHERE status = #{status}")
    long count(@Param("status") Status status);

    /** 持久化新的入驻申请。 */
    @Insert("""
            INSERT INTO ops_mall_application
                (registration_id, applicant_id, mall_id, name, callback_url, contact_name, contact_info,
                 status, commission_passed, created_at, updated_at)
            VALUES (#{registrationId}, #{applicantId}, #{mallId}, #{name}, #{callbackUrl},
                    #{contactName}, #{contactInfo}, #{status}, #{commissionPassed}, #{createdAt}, #{updatedAt})
            """)
    int insert(MallApplication application);

    /** 按预期状态更新审核状态和可补交的资料。 */
    @Update("""
            UPDATE ops_mall_application SET name = #{row.name}, callback_url = #{row.callbackUrl},
                contact_name = #{row.contactName}, contact_info = #{row.contactInfo}, status = #{row.status},
                rejection_reason = #{row.rejectionReason,jdbcType=VARCHAR},
                commission_passed = #{row.commissionPassed}, commission_note = #{row.commissionNote,jdbcType=VARCHAR},
                updated_at = #{row.updatedAt}
            WHERE id = #{row.id} AND status = #{expected}
            """)
    int update(@Param("row") MallApplication application, @Param("expected") Status expected);
}
