package groupbuy.ops.infrastructure.adapter.port;

import groupbuy.ops.domain.account.ops.adapter.port.IOpsPasswordHashPort;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** 对本地运营账号的密码进行 BCrypt 哈希和校验。 */
@Component("BCryptPasswordHasher")
public class BCryptOpsPasswordHashPort implements IOpsPasswordHashPort {

    private static final int MAX_PASSWORD_BYTES = 72;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    @Override
    public String encode(String password) {
        if (!inRange(password)) {
            throw new IllegalArgumentException("密码需要在 BCrypt 支持的字节长度以内");
        }
        return encoder.encode(password);
    }

    @Override
    public boolean matches(String password, String passwordHash) {
        return inRange(password) && passwordHash != null && encoder.matches(password, passwordHash);
    }

    private boolean inRange(String password) {
        return password != null && !password.isEmpty()
                && password.getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES;
    }
}
