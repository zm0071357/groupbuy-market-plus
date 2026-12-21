package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.domain.shop.onboarding.model.valobj.ShopApplicationStatusEnum;
import groupbuy.ops.infrastructure.dao.po.ShopAccountPO;
import groupbuy.ops.infrastructure.dao.po.ShopApplicationPO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 访问商铺申请、经营账号和审核历史。 */
public interface IShopApplicationDao {
    /** 根据商城和首次提交键定位申请。 */
    ShopApplicationPO findSubmission(@Param("mallId") String mallId, @Param("key") String key);

    /** 依据编号加载申请，指定商城时同时校验归属，并可持有行锁。 */
    ShopApplicationPO find(@Param("id") long id, @Param("mallId") String mallId, @Param("lock") boolean lock);

    /** 按编号升序读取下一页。 */
    List<ShopApplicationPO> list(@Param("status") ShopApplicationStatusEnum status,
                                 @Param("afterId") long afterId, @Param("limit") int limit);

    /** 保存首次提交资料及不可变指纹。 */
    int insert(@Param("row") ShopApplicationPO row, @Param("key") String key);

    /** 使用原版本和状态条件保存新的资料和审核状态。 */
    int update(@Param("row") ShopApplicationPO row, @Param("expectedVersion") long expectedVersion,
               @Param("expectedStatus") ShopApplicationStatusEnum expectedStatus);

    /** 插入经营账号并回填主键。 */
    int insertShopAccount(ShopAccountPO account);

    /** 保存此次审核的结果版本和审核人。 */
    int insertReview(@Param("row") ShopApplicationPO row, @Param("reviewerId") long reviewerId,
                     @Param("decision") String decision);
}
