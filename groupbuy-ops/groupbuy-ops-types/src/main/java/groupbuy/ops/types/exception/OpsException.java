package groupbuy.ops.types.exception;

import groupbuy.ops.types.enums.OpsErrorCodeEnum;

/** 拒绝无效的运营用例请求。 */
public class OpsException extends RuntimeException {
    private final OpsErrorCodeEnum error;

    public OpsException(OpsErrorCodeEnum error) {
        this(error, error.getMessage());
    }

    public OpsException(OpsErrorCodeEnum error, String message) {
        super(message);
        this.error = error;
    }

    /** 返回统一错误映射所需的业务类型。 */
    public OpsErrorCodeEnum getError() {
        return error;
    }
}
