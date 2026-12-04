package groupbuy.ops.types;

/** 拒绝无效的运营用例请求。 */
public class OpsException extends RuntimeException {
    private final OpsError error;

    public OpsException(OpsError error) {
        this(error, error.getMessage());
    }

    public OpsException(OpsError error, String message) {
        super(message);
        this.error = error;
    }

    /** 返回统一错误映射所需的业务类型。 */
    public OpsError getError() {
        return error;
    }
}
