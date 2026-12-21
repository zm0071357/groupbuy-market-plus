package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.types.annotation.MerchantFeatureComponent;
import groupbuy.ops.domain.account.merchant.adapter.port.IMerchantPasswordPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** 使用 BCrypt 为商家账号保存带盐密码哈希。 */
@MerchantFeatureComponent
@Component("BCryptPasswordPort")
public class BCryptMerchantPasswordPort implements IMerchantPasswordPort {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final String dummyHash = encoder.encode(UUID.randomUUID().toString());

    @Override
    public String hash(String password) {
        return encoder.encode(password);
    }

    @Override
    public boolean matches(String password, String passwordHash) {
        boolean matches = encoder.matches(password, passwordHash == null ? dummyHash : passwordHash);
        return passwordHash != null && matches;
    }
}
