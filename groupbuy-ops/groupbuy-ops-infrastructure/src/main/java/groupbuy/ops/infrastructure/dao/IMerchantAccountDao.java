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

    /** 建立或独占锁定邮箱对应的账号行。 */
    void ensureShopContact(@Param("email") String email);

    /** 从邮箱索引读取当前已被独占锁定的商家账号。 */
    MerchantAccountPO selectByEmailForUpdate(@Param("email") String email);

    /** 仅为待激活的商铺联系人一次性写入密码并启用。 */
    int activateShopContact(@Param("id") long id, @Param("email") String email, @Param("passwordHash") String passwordHash);
}
