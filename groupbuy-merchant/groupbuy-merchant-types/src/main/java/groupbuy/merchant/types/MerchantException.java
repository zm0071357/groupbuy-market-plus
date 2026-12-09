package groupbuy.merchant.types;

/** 商家端可返回给调用方的业务异常。 */
public final class MerchantException extends RuntimeException {

    private final MerchantError error;

    public MerchantException(MerchantError error) {
        this(error, error.getMessage());
    }

    public MerchantException(MerchantError error, String message) {
        super(message);
        this.error = error;
    }

    /** 返回异常对应的稳定业务错误。 */
    public MerchantError getError() {
        return error;
    }
}
