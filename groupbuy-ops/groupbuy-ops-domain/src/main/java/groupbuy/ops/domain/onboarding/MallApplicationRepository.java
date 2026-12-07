package groupbuy.ops.domain.onboarding;

import groupbuy.ops.domain.onboarding.MallApplication.Status;

import java.util.List;
import java.util.Optional;

/** 商城入驻申请的归属、条件更新和分页契约。 */
public interface MallApplicationRepository {

    /** 新建申请，唯一键已存在时返回 false。 */
    boolean insert(MallApplication application);

    /** 根据商城标识和申请人查找已有申请。 */
    Optional<MallApplication> find(String mallId, String applicantId);

    /** 查询申请详情，写入事务可锁定申请直到提交。 */
    Optional<MallApplication> find(long id, boolean lock);

    /** 仅当申请仍处于预期状态时更新。 */
    boolean update(MallApplication application, Status expected);

    /** 按状态和游标正序查询申请。 */
    List<MallApplication> list(Status status, long afterId, int limit);

    /** 返回指定状态的申请数量。 */
    long count(Status status);
}
