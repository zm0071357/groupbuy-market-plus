package groupbuy.ops.domain.mall.management.adapter.repository;

import groupbuy.ops.domain.mall.management.model.valobj.MallActivityPolicy;

import java.util.Optional;

/** 按商城读写日常拼团和大促共用的玩法与优惠策略设置。 */
public interface MallActivityPolicyRepository {

    /** 查询商城已保存的策略。 */
    Optional<MallActivityPolicy> find(String mallId);

    /** 原子保存两个允许列表对应的配置。 */
    void save(String mallId, MallActivityPolicy policy);
}
