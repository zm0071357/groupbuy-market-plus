package groupbuy.merchant.types;

/** 商家端可返回给调用方的业务异常。 */
public final class MerchantException extends RuntimeException {

    private final MerchantError error;
    private final String createdUsername;

    public MerchantException(MerchantError error) {
        this(error, error.getMessage());
    }

    public MerchantException(MerchantError error, String message) {
        this(error, message, null);
    }

    /** 注册已提交但没有返回会话时，携带该次分配的账号名。 */
    public MerchantException(MerchantError error, String message, String createdUsername) {
        super(message);
        this.error = error;
        this.createdUsername = createdUsername;
    }

    /** 返回已提交账号的用户名。 */
    public String getCreatedUsername() {
        return createdUsername;
    }

    /** 返回异常对应的稳定业务错误。 */
    public MerchantError getError() {
        return error;
    }
}
