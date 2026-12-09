package groupbuy.merchant.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/** 商家平台账号表行，写入时由 MyBatis 回填主键。 */
@Getter
@AllArgsConstructor
public class MerchantAccountPO {

    @Setter
    private Long id;
    private final String email;
    private final String passwordHash;
    private final String role;
    private final boolean enabled;
    private final String username;
}
