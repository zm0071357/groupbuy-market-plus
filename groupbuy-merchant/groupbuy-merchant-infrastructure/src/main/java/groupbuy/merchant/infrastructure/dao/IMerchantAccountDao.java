package groupbuy.merchant.infrastructure.dao;

import groupbuy.merchant.infrastructure.dao.po.MerchantAccountPO;
import org.apache.ibatis.annotations.Param;

/** 映射商家端账号写入和查询。 */
public interface IMerchantAccountDao {
    MerchantAccountPO selectByEmail(@Param("email") String email);

    MerchantAccountPO selectById(@Param("id") long id);

    int insert(MerchantAccountPO account);
}
