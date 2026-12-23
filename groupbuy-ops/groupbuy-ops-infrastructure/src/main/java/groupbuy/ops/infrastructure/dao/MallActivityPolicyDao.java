package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.MallActivityPolicyPO;
import org.apache.ibatis.annotations.Param;

/** 读取和保存商城活动规则在共用库中的配置。 */
public interface MallActivityPolicyDao {

    /** 查询指定商城配置，未保存时返回 null。 */
    MallActivityPolicyPO find(@Param("mallId") String mallId);

    /** 新增或更新指定商城的玩法与优惠策略。 */
    void save(@Param("mallId") String mallId, @Param("playMask") int playMask,
              @Param("discountMask") int discountMask);
}
