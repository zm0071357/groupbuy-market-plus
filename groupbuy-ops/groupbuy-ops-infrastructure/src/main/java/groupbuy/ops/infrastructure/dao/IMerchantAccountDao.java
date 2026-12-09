package groupbuy.ops.infrastructure.dao;

import groupbuy.ops.infrastructure.dao.po.MerchantAccountPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 映射商家端账号写入和查询。 */
@Mapper
public interface IMerchantAccountDao {
    MerchantAccountPO selectByEmail(@Param("email") String email);

    MerchantAccountPO selectById(@Param("id") long id);

    int insert(MerchantAccountPO account);
}
