package groupbuy.ops.domain.account.merchant.service;

import groupbuy.ops.types.enums.MerchantErrorCodeEnum;
import groupbuy.ops.types.exception.MerchantException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/** 邮箱登录标识、验证码和密码的字段规则。 */
public final class AccountPolicy {

    private static final Pattern EMAIL = Pattern.compile(
            "[a-z0-9!#$%&'*+/=?^_`{|}~-]+(?:[.][a-z0-9!#$%&'*+/=?^_`{|}~-]+)*"
                    + "@[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
                    + "(?:[.][a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+");

    private AccountPolicy() {
    }

    /** 返回去首尾空白、小写的邮箱，保留别名字符。 */
    public static String normalizeEmail(String input) {
        String email = input == null ? "" : input.strip().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || email.indexOf('@') > 64 || !EMAIL.matcher(email).matches()) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "请输入有效的邮箱地址");
        }
        return email;
    }

    /** 校验注册密码的 UTF-8 字节数，保证 BCrypt 完整处理密码。 */
    public static void validateRegistrationPassword(String password) {
        int size = password == null ? 0 : password.getBytes(StandardCharsets.UTF_8).length;
        if (size < 8 || size > 72 || password.isBlank() || password.indexOf(0) >= 0) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_PARAMETER, "密码须为 8 至 72 个 UTF-8 字节");
        }
    }

    /** 登录可兼容商城发放的较短密码，超过 BCrypt 上限的凭据直接拒绝。 */
    public static boolean acceptsLoginPassword(String password) {
        return password != null && !password.isBlank() && password.indexOf(0) < 0
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    /** 验证码为 6 位十进制数字。 */
    public static void validateVerificationCode(String verificationCode) {
        if (verificationCode == null || !verificationCode.matches("[0-9]{6}")) {
            throw new MerchantException(MerchantErrorCodeEnum.INVALID_VERIFICATION_CODE);
        }
    }
}
