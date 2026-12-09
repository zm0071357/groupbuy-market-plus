package groupbuy.merchant.domain.account.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.experimental.Accessors;

/** 隔离同一邮箱在不同认证步骤使用的验证码。 */
@Getter
@Accessors(fluent = true)
@AllArgsConstructor
public enum VerificationPurpose {
    REGISTRATION("registration"),
    LOGIN("login"),
    OPERATOR_BINDING("operator-binding");

    /** Redis 命名和验证码摘要使用的稳定标识。 */
    private final String key;
}
