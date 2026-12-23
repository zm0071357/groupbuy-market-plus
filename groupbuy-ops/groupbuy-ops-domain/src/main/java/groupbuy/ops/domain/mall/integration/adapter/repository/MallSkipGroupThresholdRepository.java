package groupbuy.ops.domain.mall.integration.adapter.repository;

import groupbuy.ops.domain.mall.integration.model.valobj.MallSkipGroupThresholdVO;

import java.util.Optional;

/** 读写商城的免拼开关和机会获取门槛。 */
public interface MallSkipGroupThresholdRepository {

    /** 查询指定商城保存的免拼设置，未配置时返回空值容器。 */
    Optional<MallSkipGroupThresholdVO> find(String mallId);

    /** 原子保存指定商城的免拼设置。 */
    void save(String mallId, MallSkipGroupThresholdVO threshold);
}
