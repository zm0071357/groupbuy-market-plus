package groupbuy.ops.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 商家平台首次提交标识与后端幂等键的映射。 */
@Mapper
public interface ISubmissionKeyDao {

    /** 为同一申请人和页面提交标识保留第一个写入的幂等键。 */
    void insertIfAbsent(@Param("applicantId") long applicantId, @Param("submissionId") String submissionId,
                        @Param("key") String key);

    /** 返回已经持久化的幂等键。 */
    String find(@Param("applicantId") long applicantId, @Param("submissionId") String submissionId);

    /** 按账号和后端幂等键核对历史申请归属。 */
    boolean hasKey(@Param("applicantId") long applicantId, @Param("key") String key);
}
